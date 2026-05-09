package pro.roldex.blockchain.service

import pro.roldex.blockchain.model.Block
import pro.roldex.blockchain.model.VoteTransaction
import pro.roldex.blockchain.model.api.ChainResponse
import pro.roldex.blockchain.model.api.RegisterVoteRequest
import pro.roldex.blockchain.model.api.RegisterVoteResponse
import pro.roldex.blockchain.model.api.ValidateChainResponse
import pro.roldex.blockchain.model.api.VoteResultItemResponse
import pro.roldex.blockchain.model.api.VoteResultsResponse
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class BlockchainService(
    private val chainStorage: ChainStorage,
    private val hashService: HashService,
    private val nodeId: String,
    private val voterSalt: String = System.getenv("BLOCKCHAIN_VOTER_SALT") ?: "local-voter-salt",
    private val signatureSecret: String = System.getenv("BLOCKCHAIN_SIGNATURE_SECRET") ?: "local-signature-secret"
) {
    private val lock = ReentrantLock()

    init {
        lock.withLock {
            val existingChain = chainStorage.loadChain()
            if (existingChain.isEmpty()) {
                chainStorage.saveChain(listOf(createGenesisBlock()))
            }
        }
    }

    fun getChain(): List<Block> = lock.withLock {
        chainStorage.loadChain()
    }

    fun getChainResponse(): ChainResponse = lock.withLock {
        val chain = chainStorage.loadChain()
        ChainResponse(
            blocksCount = chain.size,
            chain = chain
        )
    }

    fun validateChain(): ValidateChainResponse = lock.withLock {
        val chain = chainStorage.loadChain()
        val valid = isChainValid(chain)
        ValidateChainResponse(
            valid = valid,
            blocksCount = chain.size,
            lastHash = chain.lastOrNull()?.currentHash
        )
    }

    fun registerVote(request: RegisterVoteRequest): RegisterVoteResponse = lock.withLock {
        validateRegisterVoteRequest(request)

        val chain = chainStorage.loadChain()
        val voterHash = buildVoterHash(
            userId = request.userId,
            voteId = request.voteId
        )

        if (hasDuplicateVote(chain, request.voteId, voterHash)) {
            throw DuplicateVoteException(request.voteId, voterHash)
        }

        val transactionId = request.requestId.ifBlank { UUID.randomUUID().toString() }
        val serverSignature = buildServerSignature(request, voterHash)
        val transaction = createVoteTransaction(
            transactionId = transactionId,
            voteId = request.voteId,
            choiceId = request.choiceId,
            voterHash = voterHash,
            createdAt = request.createdAt,
            serverSignature = serverSignature
        )

        val lastBlock = chain.last()
        val newBlock = createBlock(
            index = lastBlock.index + 1,
            previousHash = lastBlock.currentHash,
            transactions = listOf(transaction),
            timestamp = request.createdAt
        )

        val updatedChain = chain + newBlock
        chainStorage.saveChain(updatedChain)

        RegisterVoteResponse(
            status = "CONFIRMED",
            transactionId = transaction.transactionId,
            transactionHash = transaction.txHash,
            blockIndex = newBlock.index,
            blockHash = newBlock.currentHash,
            confirmations = 1
        )
    }

    fun getVoteResults(voteId: Long): VoteResultsResponse = lock.withLock {
        val transactions = chainStorage.loadChain()
            .asSequence()
            .flatMap { it.transactions.asSequence() }
            .filter { it.voteId == voteId }
            .toList()

        val results = transactions
            .groupingBy { it.choiceId }
            .eachCount()
            .entries
            .sortedBy { it.key }
            .map { (choiceId, votesCount) ->
                VoteResultItemResponse(
                    choiceId = choiceId,
                    votesCount = votesCount.toLong()
                )
            }

        VoteResultsResponse(
            voteId = voteId,
            totalVotes = transactions.size.toLong(),
            results = results
        )
    }

    private fun isChainValid(chain: List<Block>): Boolean {
        if (chain.isEmpty()) {
            return false
        }

        chain.forEachIndexed { index, block ->
            if (!areTransactionHashesValid(block.transactions)) {
                return false
            }

            val expectedBlockHash = hashService.calculateBlockHash(block)
            if (block.currentHash != expectedBlockHash) {
                return false
            }

            if (index == 0) {
                if (block.previousHash != GENESIS_PREVIOUS_HASH || block.index != 0L) {
                    return false
                }
            } else {
                val previousBlock = chain[index - 1]
                if (block.index != previousBlock.index + 1) {
                    return false
                }
                if (block.previousHash != previousBlock.currentHash) {
                    return false
                }
            }
        }

        return true
    }

    private fun areTransactionHashesValid(transactions: List<VoteTransaction>): Boolean =
        transactions.all { transaction ->
            transaction.txHash == hashService.calculateTransactionHash(transaction)
        }

    private fun validateRegisterVoteRequest(request: RegisterVoteRequest) {
        if (request.createdAt.isBlank()) {
            throw RequestValidationException("Field 'createdAt' must not be blank")
        }

        if (!isSupportedDateTime(request.createdAt)) {
            throw RequestValidationException(
                "Field 'createdAt' must be an ISO-8601 datetime string, for example 2026-05-02T18:30:00 or 2026-05-02T18:30:00Z"
            )
        }

        if (request.requestId.isBlank()) {
            throw RequestValidationException("Field 'requestId' must not be blank")
        }
    }

    private fun isSupportedDateTime(value: String): Boolean =
        try {
            Instant.parse(value)
            true
        } catch (_: DateTimeParseException) {
            try {
                LocalDateTime.parse(value)
                true
            } catch (_: DateTimeParseException) {
                false
            }
        }

    private fun hasDuplicateVote(chain: List<Block>, voteId: Long, voterHash: String): Boolean =
        chain.asSequence()
            .flatMap { it.transactions.asSequence() }
            .any { transaction ->
                transaction.voteId == voteId && transaction.voterHash == voterHash
            }

    private fun buildVoterHash(userId: Long, voteId: Long): String =
        hashService.sha256("$userId:$voteId:$voterSalt")

    private fun buildServerSignature(request: RegisterVoteRequest, voterHash: String): String =
        hashService.sha256(
            listOf(
                request.requestId,
                request.voteId.toString(),
                request.choiceId.toString(),
                voterHash,
                request.createdAt,
                signatureSecret
            ).joinToString("|")
        )

    private fun createVoteTransaction(
        transactionId: String,
        voteId: Long,
        choiceId: Long,
        voterHash: String,
        createdAt: String,
        serverSignature: String
    ): VoteTransaction {
        val template = VoteTransaction(
            transactionId = transactionId,
            voteId = voteId,
            choiceId = choiceId,
            voterHash = voterHash,
            createdAt = createdAt,
            serverSignature = serverSignature,
            txHash = ""
        )

        return template.copy(
            txHash = hashService.calculateTransactionHash(template)
        )
    }

    private fun createBlock(
        index: Long,
        previousHash: String,
        transactions: List<VoteTransaction>,
        timestamp: String
    ): Block {
        val nonce = 0L
        val currentHash = hashService.calculateBlockHash(
            index = index,
            timestamp = timestamp,
            previousHash = previousHash,
            transactions = transactions,
            nonce = nonce,
            validatorNodeId = nodeId
        )

        return Block(
            index = index,
            timestamp = timestamp,
            previousHash = previousHash,
            transactions = transactions,
            nonce = nonce,
            validatorNodeId = nodeId,
            currentHash = currentHash
        )
    }

    private fun createGenesisBlock(): Block {
        val timestamp = Instant.now().toString()
        val currentHash = hashService.calculateBlockHash(
            index = 0L,
            timestamp = timestamp,
            previousHash = GENESIS_PREVIOUS_HASH,
            transactions = emptyList(),
            nonce = 0L,
            validatorNodeId = nodeId
        )

        return Block(
            index = 0L,
            timestamp = timestamp,
            previousHash = GENESIS_PREVIOUS_HASH,
            transactions = emptyList(),
            nonce = 0L,
            validatorNodeId = nodeId,
            currentHash = currentHash
        )
    }

    private companion object {
        const val GENESIS_PREVIOUS_HASH = "0"
    }
}

class DuplicateVoteException(
    val voteId: Long,
    val voterHash: String
) : IllegalStateException("Vote already registered for voteId=$voteId")

class RequestValidationException(
    override val message: String
) : IllegalArgumentException(message)
