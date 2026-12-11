package com.legendclub.barberia.data

import com.legendclub.barberia.data.SupabaseClientProvider.client
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class LegalAcceptanceRow(
    @SerialName("accepted_at") val acceptedAt: String,
)

object LegalAcceptanceRepository {
    suspend fun acceptedAt(userId: String, documentVersion: String): String? = try {
        client.from("legal_acceptances").select(columns = Columns.list("accepted_at")) {
            filter {
                eq("user_id", userId)
                eq("document_version", documentVersion)
            }
        }.decodeList<LegalAcceptanceRow>().firstOrNull()?.acceptedAt
    } catch (_: Exception) {
        null
    }

    suspend fun record(userId: String, documentVersion: String, acceptedAt: String) {
        client.from("legal_acceptances").insert(
            mapOf(
                "user_id" to userId,
                "document_version" to documentVersion,
                "accepted_at" to acceptedAt,
                "platform" to "android",
            ),
        )
    }
}
