package pro.roldex.blockchain.service

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pro.roldex.blockchain.model.Block
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

interface ChainStorage {
    fun loadChain(): List<Block>
    fun saveChain(chain: List<Block>)
}

@Serializable
private data class ChainFilePayload(
    val chain: List<Block>
)

class FileChainStorage(
    private val path: Path = Paths.get(System.getenv("CHAIN_FILE_PATH") ?: "data/blockchain-chain.json"),
    private val json: Json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }
) : ChainStorage {

    override fun loadChain(): List<Block> {
        if (!path.exists()) {
            return emptyList()
        }

        val content = path.readText()
        if (content.isBlank()) {
            return emptyList()
        }

        return json.decodeFromString<ChainFilePayload>(content).chain
    }

    override fun saveChain(chain: List<Block>) {
        path.parent?.let(Files::createDirectories)
        val payload = ChainFilePayload(chain)
        path.writeText(json.encodeToString(payload))
    }
}
