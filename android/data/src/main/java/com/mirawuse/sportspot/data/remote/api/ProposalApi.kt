package com.mirawuse.sportspot.data.remote.api

import com.google.gson.annotations.SerializedName
import com.mirawuse.sportspot.data.remote.RequestSession
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Tag

private const val PROPOSALS =
    "rest/v1/spot_proposals?select=" +
        "id,user_id,name,sport_type,latitude,longitude,address,surface,lighting,equipment,description,status,reject_reason,created_at"

internal interface ProposalApi {
    @GET("$PROPOSALS&order=created_at.desc,id.asc")
    suspend fun list(
        @Query("user_id") owner: String?,
        @Query("status") status: String?,
        @Query("id") id: String?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
        @Tag session: RequestSession,
    ): Response<List<ProposalRow?>>

    @Headers("Prefer: return=representation,missing=default")
    @POST(PROPOSALS)
    suspend fun create(
        @Body proposal: NewProposal,
        @Tag session: RequestSession,
    ): Response<List<ProposalRow?>>

    @POST("functions/v1/moderate-spot-proposal-v1")
    suspend fun moderate(
        @Body decision: ProposalDecision,
        @Tag session: RequestSession,
    ): Response<ModerationResult>
}

internal data class ProposalDecision(
    @SerializedName("proposal_id") val proposalId: String,
    @SerializedName("decision") val decision: String,
    @SerializedName("reason") val reason: String?,
)

internal class ModerationResult(
    @SerializedName("proposal_id") val proposalId: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("spot_id") val spotId: String? = null,
)

internal data class NewProposal(
    @SerializedName("name") val name: String,
    @SerializedName("sport_type") val sportType: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("address") val address: String?,
)

internal class ProposalRow(
    @SerializedName("id") val id: String? = null,
    @SerializedName("user_id") val userId: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("sport_type") val sportType: String? = null,
    @SerializedName("latitude") val latitude: Double? = null,
    @SerializedName("longitude") val longitude: Double? = null,
    @SerializedName("address") val address: String? = null,
    @SerializedName("surface") val surface: String? = null,
    @SerializedName("lighting") val lighting: Boolean? = null,
    @SerializedName("equipment") val equipment: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("reject_reason") val rejectReason: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
)
