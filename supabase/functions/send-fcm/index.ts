import { withSupabase } from "npm:@supabase/server@^1";
import { JWT } from "npm:google-auth-library@^10";

type NotificationRecord = {
  id: string;
  user_id: string;
  type: string;
  title: string;
  body: string;
};

type DatabaseWebhookPayload = {
  type: string;
  schema: string;
  table: string;
  record: NotificationRecord;
};

type FirebaseServiceAccount = {
  project_id: string;
  client_email: string;
  private_key: string;
};

function readFirebaseServiceAccount(): FirebaseServiceAccount {
  const encoded = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON_B64");
  if (!encoded) throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON_B64 is not configured.");

  const bytes = Uint8Array.from(atob(encoded), (character) => character.charCodeAt(0));
  const account = JSON.parse(new TextDecoder().decode(bytes)) as FirebaseServiceAccount;
  if (!account.project_id || !account.client_email || !account.private_key) {
    throw new Error("The Firebase service account JSON is missing required fields.");
  }
  return account;
}

function getGoogleAccessToken(account: FirebaseServiceAccount): Promise<string> {
  return new Promise((resolve, reject) => {
    const client = new JWT({
      email: account.client_email,
      key: account.private_key,
      scopes: ["https://www.googleapis.com/auth/firebase.messaging"],
    });

    client.authorize((error, tokens) => {
      if (error) {
        reject(error);
        return;
      }
      if (!tokens?.access_token) {
        reject(new Error("Google did not return an FCM access token."));
        return;
      }
      resolve(tokens.access_token);
    });
  });
}

function isUrgentNotification(type: string): boolean {
  return type === "message" || type === "chat" || type.startsWith("appointment");
}

function isUnregisteredToken(status: number, response: unknown): boolean {
  if (status !== 404 || !response || typeof response !== "object") return false;
  const error = (response as { error?: { details?: Array<{ errorCode?: string }> } }).error;
  return error?.details?.some((detail) => detail.errorCode === "UNREGISTERED") === true;
}

export default {
  fetch: withSupabase({ auth: "secret" }, async (request, context) => {
    if (request.method !== "POST") {
      return Response.json({ error: "Method not allowed." }, { status: 405 });
    }

    let payload: DatabaseWebhookPayload;
    try {
      payload = await request.json() as DatabaseWebhookPayload;
    } catch {
      return Response.json({ error: "Invalid JSON body." }, { status: 400 });
    }

    const record = payload?.record;
    if (
      payload.type !== "INSERT" || payload.schema !== "public" || payload.table !== "notifications" ||
      !record?.id || !record.user_id || !record.title || !record.body
    ) {
      return Response.json({ error: "Unexpected notification webhook payload." }, { status: 400 });
    }

    const { data: registrations, error: registrationError } = await context.supabaseAdmin
      .from("device_push_tokens")
      .select("token")
      .eq("user_id", record.user_id);

    if (registrationError) {
      console.error("Could not load FCM registrations:", registrationError.message);
      return Response.json({ error: "Could not load device registrations." }, { status: 500 });
    }
    if (!registrations?.length) return Response.json({ sent: 0, reason: "no_registered_devices" });

    let account: FirebaseServiceAccount;
    let accessToken: string;
    try {
      account = readFirebaseServiceAccount();
      accessToken = await getGoogleAccessToken(account);
    } catch (error) {
      console.error("Could not authorize with Firebase:", error);
      return Response.json({ error: "Firebase authorization failed." }, { status: 500 });
    }

    const messagePriority = isUrgentNotification(record.type) ? "high" : "normal";
    const results = await Promise.all(registrations.map(async ({ token }: { token: string }) => {
      try {
        const response = await fetch(
          `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(account.project_id)}/messages:send`,
          {
            method: "POST",
            headers: {
              "Authorization": `Bearer ${accessToken}`,
              "Content-Type": "application/json",
            },
            body: JSON.stringify({
              message: {
                token,
                notification: { title: record.title, body: record.body },
                data: {
                  notification_id: record.id,
                  notification_type: record.type,
                },
                android: {
                  priority: messagePriority,
                  notification: {
                    channel_id: "account-updates-v3",
                    visibility: "PRIVATE",
                  },
                },
              },
            }),
          },
        );

        const result = await response.json().catch(() => null);
        if (response.ok) return { sent: true, token };

        if (isUnregisteredToken(response.status, result)) {
          const { error } = await context.supabaseAdmin
            .from("device_push_tokens")
            .delete()
            .eq("token", token);
          if (error) console.error("Could not remove expired FCM token:", error.message);
          return { sent: false, invalid: true, token };
        }

        console.error("FCM rejected a notification:", response.status, result);
        return { sent: false, token };
      } catch (error) {
        console.error("FCM request failed:", error);
        return { sent: false, token };
      }
    }));

    const sent = results.filter((result) => result.sent).length;
    const invalid = results.filter((result) => "invalid" in result).length;
    const failed = results.length - sent - invalid;
    if (failed > 0) {
      return Response.json({ sent, invalid_removed: invalid, failed }, { status: 502 });
    }
    return Response.json({ sent, invalid_removed: invalid });
  }),
};
