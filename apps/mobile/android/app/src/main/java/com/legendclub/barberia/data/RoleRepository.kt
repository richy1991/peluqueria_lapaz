package com.legendclub.barberia.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

enum class AccountRoute { CLIENT, BARBER, COMPLETE_PROFILE, UNSUPPORTED }

data class ActiveBarber(val id: String, val displayName: String)

@Serializable
private data class BarberProfileRow(val id: String, @SerialName("display_name") val displayName: String)

@Serializable
private data class ClientProfileRow(
    @SerialName("full_name") val fullName: String? = null,
    val phone: String? = null,
)

object RoleRepository {
    private data class CachedBarber(val profile: ActiveBarber?, val fetchedAtMillis: Long)

    private val activeBarbers = ConcurrentHashMap<String, CachedBarber>()
    private const val BARBER_CACHE_TTL_MS = 60_000L

    suspend fun activeBarber(): ActiveBarber? {
        val supabase = SupabaseClientProvider.client
        val userId = supabase.auth.currentSessionOrNull()?.user?.id ?: return null
        val cached = activeBarbers[userId]
        if (cached != null && System.currentTimeMillis() - cached.fetchedAtMillis < BARBER_CACHE_TTL_MS) {
            return cached.profile
        }
        return fetchActiveBarber(userId)
    }

    private suspend fun fetchActiveBarber(userId: String): ActiveBarber? {
        val barber = SupabaseClientProvider.client.from("barber_profiles").select(columns = Columns.list("id", "display_name")) {
            filter { eq("user_id", userId); eq("active", true) }
        }.decodeList<BarberProfileRow>().firstOrNull()?.let { ActiveBarber(it.id, it.displayName) }
        activeBarbers[userId] = CachedBarber(barber, System.currentTimeMillis())
        return barber
    }

    suspend fun accountRoute(): AccountRoute {
        val supabase = SupabaseClientProvider.client
        val userId = supabase.auth.currentSessionOrNull()?.user?.id
            ?: return AccountRoute.UNSUPPORTED

        val (barber, profile) = coroutineScope {
            val barberRequest = async { fetchActiveBarber(userId) }
            val profileRequest = async {
                supabase.from("profiles").select(columns = Columns.list("full_name", "phone")) {
                    filter { eq("id", userId) }
                }.decodeList<ClientProfileRow>().firstOrNull()
            }
            barberRequest.await() to profileRequest.await()
        }
        if (barber != null) return AccountRoute.BARBER
        val hasCompleteProfile = profile?.let { !it.fullName.isNullOrBlank() && !it.phone.isNullOrBlank() } == true
        return if (hasCompleteProfile) {
            AccountRoute.CLIENT
        } else {
            AccountRoute.COMPLETE_PROFILE
        }
    }
}
