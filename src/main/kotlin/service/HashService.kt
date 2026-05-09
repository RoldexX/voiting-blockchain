package pro.roldex.blockchain.service

import java.security.MessageDigest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pro.roldex.blockchain.model.Block
import pro.roldex.blockchain.model.VoteTransaction

interface HashService {
    fun sha256(value: String): String
    fun calculateTransactionHash(transaction: VoteTransaction): String
    fun calculateBlockHash(
        index: Long,
        timestamp: String,
        previousHash: String,
        transactions: List<VoteTransaction>,
        nonce: Long,
        validatorNodeId: String
    ): String

    fun calculateBlockHash(block: Block): String = calculateBlockHash(
        index = block.index,
        timestamp = block.timestamp,
        previousHash = block.previousHash,
        transactions = block.transactions,
        nonce = block.nonce,
        validatorNodeId = block.validatorNodeId
    )
}

class Sha256HashService(
    private val json: Json = Json { encodeDefaults = true }
) : HashService {

    override fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    override fun calculateTransactionHash(transaction: VoteTransaction): String {
        val payload = listOf(
            transaction.transactionId,
            transaction.voteId.toString(),
            transaction.choiceId.toString(),
            transaction.voterHash,
            transaction.createdAt,
            transaction.serverSignature
        ).joinToString("|")

        return sha256(payload)
    }

    override fun calculateBlockHash(
        index: Long,
        timestamp: String,
        previousHash: String,
        transactions: List<VoteTransaction>,
        nonce: Long,
        validatorNodeId: String
    ): String {
        val serializedTransactions = json.encodeToString(transactions)
        return sha256(
            buildString {
                append(index)
                append(timestamp)
                append(previousHash)
                append(serializedTransactions)
                append(nonce)
                append(validatorNodeId)
            }
        )
    }
}
