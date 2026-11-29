package com.shaheem.buildtrack.data.remote

enum class EvidenceProblem(val explanation: String) {
    SIGN_IN("Please sign in again."),
    ACCESS("Project membership or the committed evidence path does not authorize this request."),
    FIRESTORE_ACCESS("The evidence service could not read Firestore using your Firebase session. Check published Firestore authorization and service availability."),
    CONFIGURATION("Evidence service is not configured."),
    RESERVATIONS("Check the Supabase reservation migration, table permissions and server configuration."),
    STORAGE("Check the private defect-evidence bucket, its limits and server-side Storage access."),
    PENDING("The cloud photograph is not confirmed yet, or requires legacy migration."),
    CONFLICT("The evidence reservation or stored bytes differ. The local photograph is retained; no overwrite was attempted."),
    NETWORK("Connection interrupted. The local photograph is retained and synchronization will retry."),
    LOCAL_FILE("The local photograph is missing or exceeds 5 MB. The report is retained."),
    PROTOCOL("The evidence response does not match protocol v2 or the expected object path."),
    SERVER("Evidence service is unavailable. Synchronization will retry.")
}

class EvidenceException(val stage: String, val httpStatus: Int? = null, val problem: EvidenceProblem) :
    IllegalStateException("Photo $stage${httpStatus?.let { " (HTTP $it)" }.orEmpty()}: ${problem.explanation}")

/** Contains only fixed stage/result labels and numeric HTTP status, never tokens, URLs or user data. */
data class EvidenceEvent(val stage: String, val httpStatus: Int?, val result: String)

internal fun evidenceProblem(status: Int, serverError: String?): EvidenceProblem = when {
    status == 401 -> EvidenceProblem.SIGN_IN
    status == 403 && serverError in setOf("Firestore authorization unavailable", "Firestore access denied") -> EvidenceProblem.FIRESTORE_ACCESS
    status == 403 -> EvidenceProblem.ACCESS
    serverError in setOf("Unable to reserve evidence", "Evidence registry unavailable", "Unable to confirm evidence") -> EvidenceProblem.RESERVATIONS
    serverError in setOf("Storage server unavailable", "Unable to sign evidence upload", "Unable to inspect stored photograph") -> EvidenceProblem.STORAGE
    status == 404 -> EvidenceProblem.PENDING
    status == 409 -> EvidenceProblem.CONFLICT
    status == 400 -> EvidenceProblem.PROTOCOL
    else -> EvidenceProblem.SERVER
}
