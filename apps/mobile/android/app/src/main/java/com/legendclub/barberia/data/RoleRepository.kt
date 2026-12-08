package com.legendclub.barberia.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns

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
    suspend fun activeBarber(): ActiveBarber? {
        val supabase = SupabaseClientProvider.client
        val userId = supabase.auth.currentSessionOrNull()?.user?.id ?: return null
        return supabase.from("barber_profiles").select(columns = Columns.list("id", "display_name")) {
            filter { eq("user_id", userId); eq("active", true) }
        }.decodeList<BarberProfileRow>().firstOrNull()?.let { ActiveBarber(it.id, it.displayName) }
    }

    suspend fun accountRoute(): AccountRoute {
        val supabase = SupabaseClientProvider.client
        val userId = supabase.auth.currentSessionOrNull()?.user?.id
            ?: return AccountRoute.UNSUPPORTED

        val barber = activeBarber()
        if (barber != null) return AccountRoute.BARBER

        val profile = supabase.from("profiles").select(columns = Columns.list("full_name", "phone")) {
            filter { eq("id", userId) }
        }.decodeList<ClientProfileRow>().firstOrNull()
        val hasCompleteProfile = profile?.let { !it.fullName.isNullOrBlank() && !it.phone.isNullOrBlank() } == true
        return if (hasCompleteProfile) {
            AccountRoute.CLIENT
        } else {
            AccountRoute.COMPLETE_PROFILE
        }
    }
}
