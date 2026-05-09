package pro.roldex.blockchain.model

import kotlinx.serialization.Serializable

@Serializable
data class VoteTransaction(
    val transactionId: String,
    val voteId: Long,
    val choiceId: Long,
    val voterHash: String,
    val createdAt: String,
    val serverSignature: String,
    val txHash: String
)
