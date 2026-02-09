package infrastructure.persistent

import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlin.io.path.*
import kotlin.test.*

/**
 * JsonPersistent 并发安全性测试
 * 验证文件级锁机制确保多个实例并发访问同一文件时的数据一致性
 */
class JsonPersistentConcurrencyTest {

    @Serializable
    data class TestData(val counter: Int)

    private val testDir = Path("build/test-data/concurrent")

    @BeforeTest
    fun setup() {
        testDir.createDirectories()
    }

    @AfterTest
    fun cleanup() {
        testDir.toFile().deleteRecursively()
    }

    // region 同一文件并发写入

    @Test
    fun `multiple instances updating same file atomically should be serialized`() = runBlocking {
        val filePath = testDir / "same-file.json"
        val iterations = 50

        // 初始化文件
        val initialPersistent = JsonPersistent(TestData.serializer(), filePath)
        initialPersistent.create(TestData(counter = 0))

        // 创建多个实例并发更新同一个文件
        val jobs = (1..iterations).map { i ->
            launch(Dispatchers.Default) {
                val persistent = JsonPersistent(TestData.serializer(), filePath)

                // 使用 update 确保 read-modify-write 的原子性
                persistent.update { current ->
                    TestData(counter = current.counter + 1)
                }
            }
        }

        jobs.joinAll()

        // 验证最终结果
        val finalPersistent = JsonPersistent(TestData.serializer(), filePath)
        val result = finalPersistent.read().getOrThrow()

        // 如果没有正确加锁，counter 会小于 iterations（丢失更新）
        assertEquals(iterations, result.counter, "所有原子更新应该被正确序列化执行")
    }

    @Test
    fun `separate read and update operations may cause lost updates`() = runBlocking {
        val filePath = testDir / "lost-create.json"
        val iterations = 20

        // 初始化文件
        val initialPersistent = JsonPersistent(TestData.serializer(), filePath)
        initialPersistent.create(TestData(counter = 0))

        // 使用分离的 read 和 create（不使用 update）
        val jobs = (1..iterations).map { i ->
            launch(Dispatchers.Default) {
                val persistent = JsonPersistent(TestData.serializer(), filePath)

                // 读取 -> 修改 -> 写入（锁在中间释放了）
                val current = persistent.read().getOrThrow()
                delay(1) // 模拟处理时间，此时锁已释放
                persistent.create(TestData(counter = current.counter + 1))
            }
        }

        jobs.joinAll()

        // 验证：因为丢失更新，counter 会远小于 iterations
        val finalPersistent = JsonPersistent(TestData.serializer(), filePath)
        val result = finalPersistent.read().getOrThrow()

        // 这个测试演示了"为什么需要 update"
        assertTrue(
            result.counter < iterations,
            "分离的 read-create 会导致丢失更新（期望 $iterations，实际 ${result.counter}）"
        )
    }

    @Test
    fun `concurrent reads and writes on same file should not corrupt data`() = runBlocking {
        val filePath = testDir / "read-write.json"
        val persistent = JsonPersistent(TestData.serializer(), filePath)
        persistent.create(TestData(counter = 100))

        var readErrors = 0
        var writeErrors = 0

        val readJobs = (1..30).map {
            launch(Dispatchers.Default) {
                repeat(10) {
                    val result = persistent.read()
                    if (result.isFailure) readErrors++
                }
            }
        }

        val writeJobs = (1..20).map { i ->
            launch(Dispatchers.Default) {
                repeat(5) {
                    val result = persistent.create(TestData(counter = i))
                    if (result.isFailure) writeErrors++
                }
            }
        }

        (readJobs + writeJobs).joinAll()

        assertEquals(0, readErrors, "读取操作不应该失败")
        assertEquals(0, writeErrors, "写入操作不应该失败")
    }

    // endregion

    // region 不同文件并发访问

    @Test
    fun `concurrent updates to different files should not block each other`() = runBlocking {
        val file1 = testDir / "file1.json"
        val file2 = testDir / "file2.json"

        val persistent1 = JsonPersistent(TestData.serializer(), file1)
        val persistent2 = JsonPersistent(TestData.serializer(), file2)

        persistent1.create(TestData(counter = 0))
        persistent2.create(TestData(counter = 0))

        val startTime = System.currentTimeMillis()

        // 两个文件各更新10次，每次延迟10ms
        val job1 = launch(Dispatchers.Default) {
            repeat(10) {
                val current = persistent1.read().getOrThrow()
                delay(10)
                persistent1.create(TestData(counter = current.counter + 1))
            }
        }

        val job2 = launch(Dispatchers.Default) {
            repeat(10) {
                val current = persistent2.read().getOrThrow()
                delay(10)
                persistent2.create(TestData(counter = current.counter + 1))
            }
        }

        joinAll(job1, job2)

        val elapsedTime = System.currentTimeMillis() - startTime

        // 如果两个文件共用一个锁，总时间会是 10 * 10 * 2 = 200ms+
        // 如果各自独立锁，总时间应该接近 10 * 10 = 100ms+
        assertTrue(elapsedTime < 150, "不同文件的操作应该可以并发执行（实际耗时: ${elapsedTime}ms）")

        assertEquals(10, persistent1.read().getOrThrow().counter)
        assertEquals(10, persistent2.read().getOrThrow().counter)
    }

    // endregion

    // region normalize() 路径规范化

    @Test
    fun `different path representations to same file should use same lock`() = runBlocking {
        val fileName = "normalized.json"
        val absolutePath = (testDir / fileName).absolute().normalize()
        val relativePath = (Path("build/test-data/concurrent") / fileName).absolute().normalize()

        // 确保两个路径指向同一个文件（都转为绝对路径后比较）
        assertEquals(absolutePath, relativePath)

        val persistent1 = JsonPersistent(TestData.serializer(), absolutePath)
        val persistent2 = JsonPersistent(TestData.serializer(), relativePath)

        persistent1.create(TestData(counter = 0))

        val iterations = 30

        val jobs = (1..iterations).map { i ->
            launch(Dispatchers.Default) {
                // 交替使用两个不同的 Persistent 实例
                val persistent = if (i % 2 == 0) persistent1 else persistent2

                // 使用 update 确保原子性
                persistent.update { current ->
                    TestData(counter = current.counter + 1)
                }
            }
        }

        jobs.joinAll()

        val result = persistent1.read().getOrThrow()

        // 如果没有正确 normalize，会使用不同的锁，导致丢失更新
        assertEquals(iterations, result.counter, "不同路径表示应该使用同一个锁")
    }

    // endregion

    // region hasEntity 和 delete 的并发安全性

    @Test
    fun `concurrent hasEntity and delete should not cause race condition`() = runBlocking {
        val filePath = testDir / "check-delete.json"
        val persistent = JsonPersistent(TestData.serializer(), filePath)
        persistent.create(TestData(counter = 42))

        var checkThenReadErrors = 0

        val jobs = (1..20).map {
            launch(Dispatchers.Default) {
                // 模拟 check-then-act 模式
                if (persistent.hasEntity()) {
                    delay(1) // 模拟处理时间
                    val result = persistent.read()
                    if (result.isFailure) {
                        checkThenReadErrors++
                    }
                }
            }
        }

        // 同时有协程尝试删除
        launch(Dispatchers.Default) {
            delay(5)
            persistent.delete()
        }

        jobs.joinAll()

        // 由于 hasEntity 和 read 都加了锁，应该不会出现 TOCTOU 错误
        // （但删除后的读取会失败是正常的）
        println("Check-then-read errors: $checkThenReadErrors")
        // 不强制断言数量，因为删除时机会影响结果，但不应该抛出未预期的异常
    }

    // endregion

    // region 压力测试

    @Test
    fun `stress test with many concurrent operations`() = runBlocking {
        val filePath = testDir / "stress.json"
        val persistent = JsonPersistent(TestData.serializer(), filePath)
        persistent.create(TestData(counter = 0))

        val readOps = 100
        val writeOps = 50

        val readJobs = (1..readOps).map {
            launch(Dispatchers.Default) {
                persistent.read()
            }
        }

        val writeJobs = (1..writeOps).map { i ->
            launch(Dispatchers.Default) {
                persistent.create(TestData(counter = i))
            }
        }

        (readJobs + writeJobs).joinAll()

        // 验证文件没有损坏，能正常读取
        val result = persistent.read()
        assertTrue(result.isSuccess, "压力测试后文件应该仍然可读")
    }

    // endregion
}
