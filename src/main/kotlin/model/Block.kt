package pro.roldex.blockchain.model

import kotlinx.serialization.Serializable

@Serializable
data class Block(
    val index: Long,
    val timestamp: String,
    val previousHash: String,
    val transactions: List<VoteTransaction>,
    val nonce: Long,
    val validatorNodeId: String,
    val currentHash: String
)
