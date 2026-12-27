package com.expfal.yunayu.ui.screen.quickadd

import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.AccountBalance
import com.expfal.yunayu.domain.model.AccountDeleteImpact
import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.DuplicateTagNameException
import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.domain.model.QuickAddTemplate
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TagDeleteImpact
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.Transfer
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.domain.nl.NLTransactionParser
import com.expfal.yunayu.domain.nl.ParseNaturalLanguageTransactionUseCase
import com.expfal.yunayu.domain.nl.SuggestTagsFromNoteUseCase
import com.expfal.yunayu.domain.nl.model.NlParseFailure
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.repository.TransferRepository
import com.expfal.yunayu.domain.usecase.AddParsedTransactionUseCase
import com.expfal.yunayu.domain.usecase.AddTransactionUseCase
import com.expfal.yunayu.domain.usecase.GetRecentCategoriesUseCase
import com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine
import com.expfal.yunayu.domain.usecase.RecordTransferUseCase
import com.expfal.yunayu.ui.util.parseAmountToCents
import com.expfal.yunayu.ui.util.resolvedAmountCents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.AfterEachCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext
import org.junit.jupiter.api.extension.RegisterExtension
import java.time.LocalDate

/** [QuickAddViewModel] 的 JVM 单元测试（手写 fake UseCase/仓储 + coroutines-test）。 */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickAddViewModelTest {

    @JvmField
    @RegisterExtension
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `parses amount text to cents`() {
        assertNull(parseAmountToCents(""))
        assertNull(parseAmountToCents("0"))
        assertNull(parseAmountToCents("."))
        assertNull(parseAmountToCents("0."))
        assertEquals(1250L, parseAmountToCents("12.5"))
        assertEquals(5L, parseAmountToCents("0.05"))
        assertNull(parseAmountToCents("12.345"))
        assertNull(parseAmountToCents("12345678901234567890"))
        assertEquals(2000L, resolvedAmountCents("12+8"))
        assertEquals(1650L, resolvedAmountCents("20-3.5"))
        assertNull(resolvedAmountCents("3-5"))
    }

    @Test
    fun `applyTemplate drops missing tag and account and reloads tags when type changes`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            rootTags = listOf(tag(1L, "生活"), tag(8L, "收入"))
            childrenByParent = mapOf(
                1L to listOf(tag(2L, "餐饮", parentId = 1L)),
                8L to listOf(tag(9L, "兼职", parentId = 8L)),
            )
        }
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(Account(id = 5L, name = "微信"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository(), accountRepo = accountRepo)
        runCurrent()

        viewModel.applyTemplate(
            QuickAddTemplate(
                id = 1L,
                name = "午饭",
                amountCents = 1_200L,
                type = TransactionType.EXPENSE,
                tagId = 2L,
                accountId = 5L,
                note = "午饭",
            ),
        )
        runCurrent()
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.transactionType)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)
        assertEquals(5L, viewModel.uiState.value.selectedAccountId)

        viewModel.applyTemplate(
            QuickAddTemplate(
                id = 2L,
                name = "兼职",
                amountCents = 5_000L,
                type = TransactionType.INCOME,
                tagId = 99L,
                accountId = 77L,
                note = "兼职",
            ),
        )
        runCurrent()
        assertEquals(TransactionType.INCOME, viewModel.uiState.value.transactionType)
        // 原模板标签 99L 已失效：释放 tagChosenByUser，切类型后自动回填可用推荐标签 9L
        assertEquals(9L, viewModel.uiState.value.selectedTagId)
        assertNull(viewModel.uiState.value.selectedAccountId)
    }

    @Test
    fun `loads suggestions and preselects first tag`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        assertEquals(listOf(tag(1L, "学习"), tag(2L, "社交")), viewModel.uiState.value.suggestedTags)
        assertEquals(1L, viewModel.uiState.value.selectedTagId)
    }

    @Test
    fun `selectedTagId is null when suggestions are empty`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            recentTags = emptyList()
            rootTags = emptyList()
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        assertTrue(viewModel.uiState.value.suggestedTags.isEmpty())
        assertNull(viewModel.uiState.value.selectedTagId)
    }

    @Test
    fun `amount above threshold requests confirmation without saving`() = runTest {
        val txRepo = FakeTransactionRepository()
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('1')
        viewModel.onDigit('5')
        viewModel.onDigit('0')
        viewModel.onSave()

        assertTrue(viewModel.uiState.value.confirmRequested)
        assertEquals(0, txRepo.added.size)
    }

    @Test
    fun `confirms and saves with Saved event`() = runTest {
        val txRepo = FakeTransactionRepository().apply { nextId = 42L }
        val tagRepo = FakeTagRepository().apply { recentTags = listOf(tag(1L, "学习")) }
        val viewModel = viewModel(tagRepo, txRepo)

        val events = mutableListOf<QuickAddEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.onDigit('1')
        viewModel.onDigit('5')
        viewModel.onDigit('0')
        viewModel.onSave()
        assertTrue(viewModel.uiState.value.confirmRequested)
        assertEquals(0, txRepo.added.size)

        viewModel.onConfirmNecessary()

        assertEquals(1, txRepo.added.size)
        assertEquals(15000L, txRepo.added.single().amountCents)
        assertEquals(1L, txRepo.added.single().tagId)
        assertEquals(listOf(QuickAddEvent.Saved(weekRemainingCents = 3_000L)), events)
        assertEquals("", viewModel.uiState.value.amountText)
        assertFalse(viewModel.uiState.value.confirmRequested)
    }

    @Test
    fun `saves income transaction when type switched`() = runTest {
        val txRepo = FakeTransactionRepository()
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.setType(TransactionType.INCOME)
        viewModel.onDigit('5')
        viewModel.onSave()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals(TransactionType.INCOME, txRepo.added.single().type)
        assertEquals(500L, txRepo.added.single().amountCents)
    }

    @Test
    fun `setType is ignored while saving`() = runTest {
        val gate = CompletableDeferred<Long>()
        val txRepo = FakeTransactionRepository().apply { addGate = gate }
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('1')
        viewModel.onSave()

        assertTrue(viewModel.uiState.value.saving)

        viewModel.setType(TransactionType.INCOME)
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.transactionType)

        gate.complete(7L)
        runCurrent()
        assertFalse(viewModel.uiState.value.saving)
    }

    @Test
    fun `resetForOpen resets transactionType to expense`() = runTest {
        val viewModel = viewModel(FakeTagRepository(), FakeTransactionRepository())

        viewModel.setType(TransactionType.INCOME)
        assertEquals(TransactionType.INCOME, viewModel.uiState.value.transactionType)

        viewModel.resetForOpen()
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.transactionType)
    }

    @Test
    fun `setNlMode resets transactionType to expense`() = runTest {
        val viewModel = viewModel(FakeTagRepository(), FakeTransactionRepository())

        viewModel.setType(TransactionType.INCOME)
        assertEquals(TransactionType.INCOME, viewModel.uiState.value.transactionType)

        viewModel.setNlMode(true)
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.transactionType)
    }

    @Test
    fun `income large amount confirms then saves as income`() = runTest {
        val txRepo = FakeTransactionRepository()
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.setType(TransactionType.INCOME)
        viewModel.onDigit('1')
        viewModel.onDigit('5')
        viewModel.onDigit('0')
        viewModel.onSave()

        assertTrue(viewModel.uiState.value.confirmRequested)
        assertEquals(0, txRepo.added.size)

        viewModel.onConfirmNecessary()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals(TransactionType.INCOME, txRepo.added.single().type)
        assertEquals(15000L, txRepo.added.single().amountCents)
    }

    @Test
    fun `ignores repeated save while saving`() = runTest {
        val gate = CompletableDeferred<Long>()
        val txRepo = FakeTransactionRepository().apply { addGate = gate }
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('1')
        viewModel.onDigit('2')
        viewModel.onSave()

        assertTrue(viewModel.uiState.value.saving)
        assertEquals(1, txRepo.added.size)

        viewModel.onSave()
        assertEquals(1, txRepo.added.size)

        gate.complete(7L)
        runCurrent()

        assertFalse(viewModel.uiState.value.saving)
        assertEquals(1, txRepo.added.size)
    }

    @Test
    fun `dismissConfirm clears confirmation without saving`() = runTest {
        val txRepo = FakeTransactionRepository()
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('2')
        viewModel.onDigit('0')
        viewModel.onDigit('0')
        viewModel.onSave()
        assertTrue(viewModel.uiState.value.confirmRequested)

        viewModel.onDismissConfirm()

        assertFalse(viewModel.uiState.value.confirmRequested)
        assertEquals(0, txRepo.added.size)
    }

    @Test
    fun `digit input enforces integer and fraction limits`() = runTest {
        val viewModel = viewModel(FakeTagRepository(), FakeTransactionRepository())

        repeat(7) { viewModel.onDigit('9') }
        viewModel.onDigit('1')
        assertEquals("9999999", viewModel.uiState.value.amountText)

        repeat(7) { viewModel.onDelete() }
        viewModel.onDigit('.')
        viewModel.onDigit('5')
        viewModel.onDigit('0')
        viewModel.onDigit('1')
        viewModel.onDigit('.')
        assertEquals("0.50", viewModel.uiState.value.amountText)
    }

    @Test
    fun `emits SaveFailed and keeps input when save fails`() = runTest {
        val txRepo = FakeTransactionRepository().apply { addError = RuntimeException("db down") }
        val tagRepo = FakeTagRepository().apply { recentTags = listOf(tag(1L, "学习")) }
        val viewModel = viewModel(tagRepo, txRepo)

        val events = mutableListOf<QuickAddEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.onDigit('5')
        viewModel.onSave()

        assertEquals(listOf(QuickAddEvent.SaveFailed), events)
        assertFalse(viewModel.uiState.value.saving)
        assertTrue(viewModel.uiState.value.saveFailed)
        assertEquals("5", viewModel.uiState.value.amountText)
    }

    @Test
    fun `sets saving synchronously when save starts`() = runTest {
        val gate = CompletableDeferred<Long>()
        val txRepo = FakeTransactionRepository().apply { addGate = gate }
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('1')
        viewModel.onSave()

        assertTrue(viewModel.uiState.value.saving)
        assertEquals(1, txRepo.added.size)

        gate.complete(7L)
        runCurrent()
        assertFalse(viewModel.uiState.value.saving)
    }

    @Test
    fun `refreshSuggestedTags reloads suggestions`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        assertEquals(listOf(tag(1L, "学习")), viewModel.uiState.value.suggestedTags)

        tagRepo.recentTags = listOf(tag(2L, "社交"), tag(3L, "生活"))
        viewModel.refreshSuggestedTags()
        runCurrent()

        assertEquals(listOf(tag(2L, "社交"), tag(3L, "生活")), viewModel.uiState.value.suggestedTags)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)
    }

    @Test
    fun `falls back to root tags when recent categories load fails`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            recentError = RuntimeException("db down")
            rootTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        assertEquals(listOf(tag(1L, "学习"), tag(2L, "社交")), viewModel.uiState.value.suggestedTags)
        assertEquals(1L, viewModel.uiState.value.selectedTagId)
    }

    @Test
    fun `builds root name mapping for sub tag display`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(5L, "教材", parentId = 1L))
            rootTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        assertEquals(mapOf(1L to "学习", 2L to "社交"), viewModel.uiState.value.rootNameById)
        assertEquals(1, tagRepo.treeLoads)
    }

    @Test
    fun `loadAllTags groups children by root`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            rootTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
            childrenByParent = mapOf(
                1L to listOf(tag(5L, "教材", parentId = 1L)),
                2L to listOf(tag(6L, "社团", parentId = 2L)),
            )
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.loadAllTags(TransactionType.EXPENSE)
        runCurrent()

        val mapping = viewModel.uiState.value.allTagsByRoot
        assertEquals(2, mapping.size)
        assertEquals(listOf(tag(5L, "教材", parentId = 1L)), mapping[tag(1L, "学习")])
        assertEquals(listOf(tag(6L, "社团", parentId = 2L)), mapping[tag(2L, "社交")])
    }

    @Test
    fun `setType income filters allTagsByRoot to income root only`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            rootTags = listOf(tag(1L, "学习"), tag(2L, IncomeTags.INCOME_ROOT_NAME), tag(3L, "社交"))
            childrenByParent = mapOf(
                1L to listOf(tag(11L, "教材", parentId = 1L)),
                2L to listOf(tag(21L, "生活费", parentId = 2L)),
            )
            recentTags = listOf(tag(1L, "学习"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.setType(TransactionType.INCOME)
        runCurrent()

        val mapping = viewModel.uiState.value.allTagsByRoot
        assertEquals(1, mapping.size)
        assertEquals(listOf(tag(21L, "生活费", parentId = 2L)), mapping[tag(2L, IncomeTags.INCOME_ROOT_NAME)])
        assertEquals(2, tagRepo.treeLoads)
    }

    @Test
    fun `save failure refreshes suggested tags with latest data`() = runTest {
        val txRepo = FakeTransactionRepository().apply { addError = RuntimeException("db down") }
        val tagRepo = FakeTagRepository().apply { recentTags = listOf(tag(1L, "学习")) }
        val viewModel = viewModel(tagRepo, txRepo)
        runCurrent()
        assertEquals(1L, viewModel.uiState.value.selectedTagId)

        tagRepo.recentTags = listOf(tag(2L, "社交"))
        viewModel.onDigit('5')
        viewModel.onSave()
        runCurrent()

        assertTrue(viewModel.uiState.value.saveFailed)
        assertEquals(listOf(tag(2L, "社交")), viewModel.uiState.value.suggestedTags)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)
    }

    @Test
    fun `parses NL text into draft and syncs matched tagId to selection`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            rootTags = listOf(tag(1L, "学习"), tag(2L, "生活"))
            childrenByParent = mapOf(2L to listOf(tag(11L, "餐饮", parentId = 2L)))
        }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"20\",\"tag\":\"生活·餐饮\",\"note\":\"午饭\"}"
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository(), nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()

        val state = viewModel.uiState.value
        assertNull(state.nlFailure)
        assertEquals(2000L, state.nlDraft?.amountCents)
        assertEquals("午饭", state.nlDraft?.note)
        assertEquals(11L, state.selectedTagId)
    }

    @Test
    fun `sets failure state when NL output is malformed`() = runTest {
        val nlParser = FakeNlParser().apply { generateResult = "没有 JSON 输出" }
        val viewModel = viewModel(FakeTagRepository(), FakeTransactionRepository(), nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()

        assertEquals(NlParseFailure.MALFORMED_OUTPUT, viewModel.uiState.value.nlFailure)
        assertNull(viewModel.uiState.value.nlDraft)
    }

    @Test
    fun `sets ENGINE_UNAVAILABLE when parser unavailable`() = runTest {
        val nlParser = FakeNlParser().apply { available = false }
        val viewModel = viewModel(FakeTagRepository(), FakeTransactionRepository(), nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()

        assertEquals(NlParseFailure.ENGINE_UNAVAILABLE, viewModel.uiState.value.nlFailure)
    }

    @Test
    fun `saves parsed draft preserving note type and occurredAt then emits Saved`() = runTest {
        val txRepo = FakeTransactionRepository().apply { nextId = 99L }
        val tagRepo = FakeTagRepository().apply { rootTags = listOf(tag(1L, "学习")) }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"15.5\",\"tag\":\"学习\",\"note\":\"午饭\"}"
        }
        val viewModel = viewModel(tagRepo, txRepo, nlParser)

        val events = mutableListOf<QuickAddEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭15.5")
        viewModel.onParseNl()
        runCurrent()
        viewModel.onSaveNl()
        runCurrent()

        val saved = txRepo.added.single()
        assertEquals(1550L, saved.amountCents)
        assertEquals(TransactionType.EXPENSE, saved.type)
        assertEquals("午饭", saved.note)
        assertEquals(1L, saved.tagId)
        assertTrue(saved.occurredAt > 0L)
        assertEquals(listOf(QuickAddEvent.Saved(weekRemainingCents = 3_000L)), events)
    }

    @Test
    fun `NL large amount requests confirmation then saves via confirm`() = runTest {
        val txRepo = FakeTransactionRepository()
        val tagRepo = FakeTagRepository().apply { rootTags = listOf(tag(1L, "学习")) }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"150\",\"tag\":\"学习\"}"
        }
        val viewModel = viewModel(tagRepo, txRepo, nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("买书150")
        viewModel.onParseNl()
        runCurrent()

        viewModel.onSaveNl()
        assertTrue(viewModel.uiState.value.confirmRequested)
        assertEquals(0, txRepo.added.size)

        viewModel.onConfirmNecessary()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals(15000L, txRepo.added.single().amountCents)
        assertEquals(1L, txRepo.added.single().tagId)
    }

    @Test
    fun `NL unmatched tag phrase does not leak preselected tag into save`() = runTest {
        val txRepo = FakeTransactionRepository()
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"))
            rootTags = listOf(tag(1L, "学习"))
        }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"20\",\"tag\":\"不存在·标签\"}"
        }
        val viewModel = viewModel(tagRepo, txRepo, nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()

        assertNull(viewModel.uiState.value.nlDraft?.tagId)
        assertNull(viewModel.uiState.value.nlTagId)
        assertEquals(1L, viewModel.uiState.value.selectedTagId)

        viewModel.onSaveNl()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertNull(txRepo.added.single().tagId)
    }

    @Test
    fun `NL unmatched tag phrase uses user picked tag after correction`() = runTest {
        val txRepo = FakeTransactionRepository()
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
            rootTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"20\",\"tag\":\"不存在·标签\"}"
        }
        val viewModel = viewModel(tagRepo, txRepo, nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()

        viewModel.onSelectTag(2L)
        assertEquals(2L, viewModel.uiState.value.nlTagId)

        viewModel.onSaveNl()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals(2L, txRepo.added.single().tagId)
    }

    @Test
    fun `sets NO_AMOUNT failure when NL output has JSON but no amount`() = runTest {
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"tag\":\"学习\",\"note\":\"午饭\"}"
        }
        val viewModel = viewModel(FakeTagRepository(), FakeTransactionRepository(), nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭")
        viewModel.onParseNl()
        runCurrent()

        assertEquals(NlParseFailure.NO_AMOUNT, viewModel.uiState.value.nlFailure)
        assertNull(viewModel.uiState.value.nlDraft)
    }

    @Test
    fun `NL save failure emits SaveFailed keeps draft and clears confirm`() = runTest {
        val txRepo = FakeTransactionRepository().apply { addError = RuntimeException("db down") }
        val tagRepo = FakeTagRepository().apply { rootTags = listOf(tag(1L, "学习")) }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"150\",\"tag\":\"学习\"}"
        }
        val viewModel = viewModel(tagRepo, txRepo, nlParser)

        val events = mutableListOf<QuickAddEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("买书150")
        viewModel.onParseNl()
        runCurrent()

        viewModel.onSaveNl()
        assertTrue(viewModel.uiState.value.confirmRequested)
        viewModel.onConfirmNecessary()
        runCurrent()

        assertEquals(listOf(QuickAddEvent.SaveFailed), events)
        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.confirmRequested)
        assertNotNull(viewModel.uiState.value.nlDraft)
    }

    @Test
    fun `resetForOpen clears stale amount and NL state`() = runTest {
        val tagRepo = FakeTagRepository().apply { rootTags = listOf(tag(1L, "学习")) }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"20\",\"tag\":\"学习\"}"
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository(), nlParser)

        viewModel.onDigit('5')
        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()
        assertNotNull(viewModel.uiState.value.nlDraft)

        viewModel.resetForOpen()

        val state = viewModel.uiState.value
        assertEquals("", state.amountText)
        assertFalse(state.nlMode)
        assertEquals("", state.nlInputText)
        assertNull(state.nlDraft)
        assertNull(state.nlFailure)
        assertNull(state.nlTagId)
        assertFalse(state.confirmRequested)
        assertFalse(state.saveFailed)
    }

    @Test
    fun `setType income reloads suggestions with income type`() = runTest {
        val tagRepo = FakeTagRepository().apply { recentTags = listOf(tag(1L, "学习")) }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        assertEquals(listOf(TransactionType.EXPENSE), tagRepo.recentTypeCalls)

        viewModel.setType(TransactionType.INCOME)
        runCurrent()

        assertEquals(TransactionType.INCOME, viewModel.uiState.value.transactionType)
        assertEquals(listOf(TransactionType.EXPENSE, TransactionType.INCOME), tagRepo.recentTypeCalls)
    }

    @Test
    fun `setType is ignored and does not refresh while saving`() = runTest {
        val gate = CompletableDeferred<Long>()
        val txRepo = FakeTransactionRepository().apply { addGate = gate }
        val tagRepo = FakeTagRepository().apply { recentTags = listOf(tag(1L, "学习")) }
        val viewModel = viewModel(tagRepo, txRepo)

        viewModel.onDigit('1')
        viewModel.onSave()
        assertTrue(viewModel.uiState.value.saving)
        val callsBefore = tagRepo.recentTypeCalls.size

        viewModel.setType(TransactionType.INCOME)
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.transactionType)
        assertEquals(callsBefore, tagRepo.recentTypeCalls.size)

        gate.complete(7L)
        runCurrent()
        assertFalse(viewModel.uiState.value.saving)
    }

    @Test
    fun `setType is ignored while nlParsing`() = runTest {
        val gate = CompletableDeferred<String>()
        val nlParser = FakeNlParser().apply { generateGate = gate }
        val viewModel = viewModel(FakeTagRepository(), FakeTransactionRepository(), nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        assertTrue(viewModel.uiState.value.nlParsing)

        viewModel.setType(TransactionType.INCOME)
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.transactionType)

        gate.complete("{\"amount\":\"20\"}")
        runCurrent()
        assertFalse(viewModel.uiState.value.nlParsing)
    }

    @Test
    fun `setType is ignored and does not refresh while confirmRequested`() = runTest {
        val tagRepo = FakeTagRepository().apply { recentTags = listOf(tag(1L, "学习")) }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.onDigit('1')
        viewModel.onDigit('5')
        viewModel.onDigit('0')
        viewModel.onSave()
        assertTrue(viewModel.uiState.value.confirmRequested)
        val callsBefore = tagRepo.recentTypeCalls.size

        viewModel.setType(TransactionType.INCOME)
        assertEquals(TransactionType.EXPENSE, viewModel.uiState.value.transactionType)
        assertEquals(callsBefore, tagRepo.recentTypeCalls.size)
    }

    @Test
    fun `refreshSuggestedTags in NL mode does not touch selection`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.setNlMode(true)
        viewModel.onSelectTag(2L)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)
        assertEquals(2L, viewModel.uiState.value.nlTagId)

        tagRepo.recentTags = listOf(tag(3L, "生活"))
        viewModel.refreshSuggestedTags()
        runCurrent()

        assertEquals(listOf(tag(3L, "生活")), viewModel.uiState.value.suggestedTags)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)
        assertEquals(2L, viewModel.uiState.value.nlTagId)
    }

    @Test
    fun `digital mode saves with null tagId when no tag selected`() = runTest {
        val txRepo = FakeTransactionRepository()
        val tagRepo = FakeTagRepository().apply {
            recentTags = emptyList()
            rootTags = emptyList()
        }
        val viewModel = viewModel(tagRepo, txRepo)

        viewModel.onDigit('5')
        viewModel.onSave()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertNull(txRepo.added.single().tagId)
    }

    @Test
    fun `NL mode saves with null tagId when no tag matched`() = runTest {
        val txRepo = FakeTransactionRepository()
        val tagRepo = FakeTagRepository().apply { rootTags = listOf(tag(1L, "学习")) }
        val nlParser = FakeNlParser().apply {
            generateResult = "{\"amount\":\"20\",\"note\":\"午饭\"}"
        }
        val viewModel = viewModel(tagRepo, txRepo, nlParser)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()
        assertNull(viewModel.uiState.value.nlTagId)

        viewModel.onSaveNl()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertNull(txRepo.added.single().tagId)
    }

    @Test
    fun `createSubTag in digital mode selects new tag and refreshes by type`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            rootTags = listOf(tag(1L, "学习"), tag(2L, "生活"))
            recentTags = listOf(tag(1L, "学习"))
            addSubTagResult = 99L
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.createSubTag(2L, "咖啡")
        runCurrent()

        assertEquals(99L, viewModel.uiState.value.selectedTagId)
        assertEquals(listOf(Triple(2L, "咖啡", null)), tagRepo.addedSubTags)
        assertEquals(listOf(TransactionType.EXPENSE, TransactionType.EXPENSE), tagRepo.recentTypeCalls)
    }

    @Test
    fun `createSubTag in NL mode syncs nlTagId and selectedTagId`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            rootTags = listOf(tag(1L, "学习"), tag(2L, "生活"))
            addSubTagResult = 99L
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.setNlMode(true)
        viewModel.createSubTag(2L, "咖啡")
        runCurrent()

        assertEquals(99L, viewModel.uiState.value.selectedTagId)
        assertEquals(99L, viewModel.uiState.value.nlTagId)
    }

    @Test
    fun `duplicate tag name does not crash and keeps selection`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            addSubTagError = DuplicateTagNameException("dup")
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.createSubTag(1L, "咖啡")
        runCurrent()

        assertNull(viewModel.uiState.value.selectedTagId)
    }

    @Test
    fun `createSubTag failure does not crash and keeps selection`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            addSubTagError = RuntimeException("db down")
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())

        viewModel.createSubTag(1L, "咖啡")
        runCurrent()

        assertNull(viewModel.uiState.value.selectedTagId)
    }

    @Test
    fun `editing parsed text invalidates old draft and prevents stale save`() = runTest {
        val tx = FakeTransactionRepository()
        val parser = FakeNlParser().apply { generateResult = """{"amount":"20"}""" }
        val vm = viewModel(txRepo = tx, nlParser = parser)
        vm.setNlMode(true)
        vm.onNlInputChange("午饭20")
        vm.onParseNl()
        runCurrent()
        assertNotNull(vm.uiState.value.nlDraft)
        vm.onNlInputChange("午饭30")
        vm.onSaveNl()
        assertNull(vm.uiState.value.nlDraft)
        assertTrue(tx.added.isEmpty())
    }

    @Test
    fun `reopening cancels pending parse and cannot receive the previous draft`() = runTest {
        val gate = CompletableDeferred<String>()
        val vm = viewModel(nlParser = FakeNlParser().apply { generateGate = gate })
        vm.setNlMode(true)
        vm.onNlInputChange("午饭20")
        vm.onParseNl()
        assertTrue(vm.uiState.value.nlParsing)
        vm.resetForOpen()
        gate.complete("""{"amount":"20"}""")
        runCurrent()
        assertFalse(vm.uiState.value.nlParsing)
        assertNull(vm.uiState.value.nlDraft)
    }

    @Test
    fun `delayed account load does not undo user selection`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val accounts = FakeAccountRepository().apply {
            this.accounts = listOf(account(1L, "微信"), account(2L, "支付宝"))
            lastUsedAccountId = 2L
            loadGate = gate
        }
        val vm = viewModel(accountRepo = accounts)
        vm.resetForOpen()
        vm.onSelectAccount(1L)
        gate.complete(Unit)
        runCurrent()
        assertEquals(1L, vm.uiState.value.selectedAccountId)
        assertEquals(1, accounts.loads)
    }

    @Test
    fun `resetForOpen preselects remembered account`() = runTest {
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(1L, "微信"), account(2L, "支付宝"))
            lastUsedAccountId = 2L
        }
        val viewModel = viewModel(accountRepo = accountRepo)

        viewModel.resetForOpen()
        runCurrent()

        assertEquals(listOf(account(1L, "微信"), account(2L, "支付宝")), viewModel.uiState.value.accounts)
        assertEquals(2L, viewModel.uiState.value.selectedAccountId)
    }

    @Test
    fun `resetForOpen falls back to unassigned when remembered account is deleted`() = runTest {
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(1L, "微信"))
            lastUsedAccountId = 99L
        }
        val viewModel = viewModel(accountRepo = accountRepo)

        viewModel.resetForOpen()
        runCurrent()

        assertEquals(listOf(account(1L, "微信")), viewModel.uiState.value.accounts)
        assertNull(viewModel.uiState.value.selectedAccountId)
    }

    @Test
    fun `onSelectAccount switches between account and unassigned`() = runTest {
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(1L, "微信"), account(2L, "支付宝"))
        }
        val viewModel = viewModel(accountRepo = accountRepo)
        viewModel.resetForOpen()
        runCurrent()

        viewModel.onSelectAccount(1L)
        assertEquals(1L, viewModel.uiState.value.selectedAccountId)

        viewModel.onSelectAccount(null)
        assertNull(viewModel.uiState.value.selectedAccountId)
    }

    @Test
    fun `digital save passes selected accountId through`() = runTest {
        val txRepo = FakeTransactionRepository()
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(1L, "微信"))
        }
        val viewModel = viewModel(txRepo = txRepo, accountRepo = accountRepo)
        viewModel.resetForOpen()
        runCurrent()
        viewModel.onSelectAccount(1L)

        viewModel.onDigit('5')
        viewModel.onSave()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals(1L, txRepo.added.single().accountId)
    }

    @Test
    fun `NL save passes selected accountId through draft copy`() = runTest {
        val txRepo = FakeTransactionRepository()
        val tagRepo = FakeTagRepository().apply { rootTags = listOf(tag(1L, "学习")) }
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(2L, "支付宝"))
        }
        val nlParser = FakeNlParser().apply { generateResult = "{\"amount\":\"20\",\"tag\":\"学习\"}" }
        val viewModel = viewModel(tagRepo, txRepo, nlParser, accountRepo)
        viewModel.resetForOpen()
        runCurrent()
        viewModel.onSelectAccount(2L)

        viewModel.setNlMode(true)
        viewModel.onNlInputChange("午饭20")
        viewModel.onParseNl()
        runCurrent()
        viewModel.onSaveNl()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals(2L, txRepo.added.single().accountId)
    }

    @Test
    fun `save writes last used account id after success`() = runTest {
        val txRepo = FakeTransactionRepository()
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(1L, "微信"))
        }
        val viewModel = viewModel(txRepo = txRepo, accountRepo = accountRepo)
        viewModel.resetForOpen()
        runCurrent()
        viewModel.onSelectAccount(1L)

        viewModel.onDigit('5')
        viewModel.onSave()
        runCurrent()

        assertEquals(listOf(1L), accountRepo.savedLastUsedIds)
    }

    @Test
    fun `save memory failure is silent and does not affect Saved event`() = runTest {
        val txRepo = FakeTransactionRepository()
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(1L, "微信"))
            saveLastUsedError = RuntimeException("datastore down")
        }
        val viewModel = viewModel(txRepo = txRepo, accountRepo = accountRepo)
        viewModel.resetForOpen()
        runCurrent()
        viewModel.onSelectAccount(1L)

        val events = mutableListOf<QuickAddEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.onDigit('5')
        viewModel.onSave()
        runCurrent()

        assertEquals(listOf(QuickAddEvent.Saved(weekRemainingCents = 3_000L)), events)
        assertFalse(viewModel.uiState.value.saving)
        assertFalse(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun `onSelectAccount is ignored while saving`() = runTest {
        val gate = CompletableDeferred<Long>()
        val txRepo = FakeTransactionRepository().apply { addGate = gate }
        val accountRepo = FakeAccountRepository().apply {
            accounts = listOf(account(1L, "微信"), account(2L, "支付宝"))
        }
        val viewModel = viewModel(txRepo = txRepo, accountRepo = accountRepo)
        viewModel.resetForOpen()
        runCurrent()

        viewModel.onDigit('1')
        viewModel.onSave()
        assertTrue(viewModel.uiState.value.saving)

        viewModel.onSelectAccount(2L)
        assertNull(viewModel.uiState.value.selectedAccountId)

        gate.complete(7L)
        runCurrent()
        assertFalse(viewModel.uiState.value.saving)
    }

    @Test
    fun `setTransferMode enters transfer mode`() = runTest {
        val viewModel = viewModel()

        viewModel.setTransferMode()

        assertTrue(viewModel.uiState.value.transferMode)
    }

    @Test
    fun `setType exits transfer mode`() = runTest {
        val viewModel = viewModel()
        viewModel.setTransferMode()
        assertTrue(viewModel.uiState.value.transferMode)

        viewModel.setType(TransactionType.INCOME)

        assertFalse(viewModel.uiState.value.transferMode)
        assertEquals(TransactionType.INCOME, viewModel.uiState.value.transactionType)
    }

    @Test
    fun `setNlMode exits transfer mode`() = runTest {
        val viewModel = viewModel()
        viewModel.setTransferMode()
        assertTrue(viewModel.uiState.value.transferMode)

        viewModel.setNlMode(true)

        assertFalse(viewModel.uiState.value.transferMode)
        assertTrue(viewModel.uiState.value.nlMode)
    }

    @Test
    fun `transfer save without from account shows error and does not insert`() = runTest {
        val transferRepo = FakeTransferRepository()
        val viewModel = viewModel(transferRepo = transferRepo)
        viewModel.setTransferMode()
        viewModel.onDigit('5')

        viewModel.onSave()
        runCurrent()

        assertEquals("请选择转出账户", viewModel.uiState.value.transferError)
        assertTrue(transferRepo.inserted.isEmpty())
    }

    @Test
    fun `transfer save without to account shows error and does not insert`() = runTest {
        val transferRepo = FakeTransferRepository()
        val viewModel = viewModel(transferRepo = transferRepo)
        viewModel.setTransferMode()
        viewModel.onSelectFromAccount(1L)
        viewModel.onDigit('5')

        viewModel.onSave()
        runCurrent()

        assertEquals("请选择转入账户", viewModel.uiState.value.transferError)
        assertTrue(transferRepo.inserted.isEmpty())
    }

    @Test
    fun `transfer save with same from and to shows error and does not insert`() = runTest {
        val transferRepo = FakeTransferRepository()
        val viewModel = viewModel(transferRepo = transferRepo)
        viewModel.setTransferMode()
        viewModel.onSelectFromAccount(1L)
        viewModel.onSelectToAccount(1L)
        viewModel.onDigit('5')

        viewModel.onSave()
        runCurrent()

        assertEquals("转出与转入账户不能相同", viewModel.uiState.value.transferError)
        assertTrue(transferRepo.inserted.isEmpty())
    }

    @Test
    fun `transfer save success calls recordTransferUseCase and emits Saved`() = runTest {
        val transferRepo = FakeTransferRepository().apply { nextId = 42L }
        val viewModel = viewModel(transferRepo = transferRepo)
        viewModel.setTransferMode()
        viewModel.onSelectFromAccount(1L)
        viewModel.onSelectToAccount(2L)
        viewModel.onTransferNoteChange(" 调账 ")
        viewModel.onDigit('1')
        viewModel.onDigit('2')
        viewModel.onDigit('.')

        val events = mutableListOf<QuickAddEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.onSave()
        runCurrent()

        val saved = transferRepo.inserted.single()
        assertEquals(1L, saved.fromAccountId)
        assertEquals(2L, saved.toAccountId)
        assertEquals(1200L, saved.amountCents)
        assertEquals("调账", saved.note)
        assertEquals(listOf(QuickAddEvent.Saved(weekRemainingCents = 3_000L)), events)
        assertFalse(viewModel.uiState.value.transferMode)
        assertEquals("", viewModel.uiState.value.amountText)
    }

    @Test
    fun `manualNote is passed to transaction note on save`() = runTest {
        val txRepo = FakeTransactionRepository()
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('5')
        viewModel.onManualNoteChange("午饭钱")
        viewModel.onSave()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals("午饭钱", txRepo.added.single().note)
    }

    @Test
    fun `manualNote is null when empty or blank`() = runTest {
        val txRepo = FakeTransactionRepository()
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('5')
        viewModel.onManualNoteChange("   ")
        viewModel.onSave()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertNull(txRepo.added.single().note)
    }

    @Test
    fun `manualNote is cleared after successful save`() = runTest {
        val txRepo = FakeTransactionRepository()
        val viewModel = viewModel(FakeTagRepository(), txRepo)

        viewModel.onDigit('5')
        viewModel.onManualNoteChange("午饭钱")
        viewModel.onSave()
        runCurrent()

        assertEquals("", viewModel.uiState.value.manualNote)
    }

    @Test
    fun `manualNote is cleared on resetForOpen`() = runTest {
        val viewModel = viewModel()

        viewModel.onManualNoteChange("旧备注")
        assertEquals("旧备注", viewModel.uiState.value.manualNote)

        viewModel.resetForOpen()
        assertEquals("", viewModel.uiState.value.manualNote)
    }

    @Test
    fun `note suggest fills chips after debounce while keeping frequency preselect`() = runTest {
        val standard = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(standard)
        val learning = tag(1L, "学习")
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(learning)
            rootTags = listOf(learning)
        }
        val nlParser = FakeNlParser().apply {
            generateResult = """[{"tag_name":"学习"}]"""
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository(), nlParser)
        runCurrent()
        assertEquals(1L, viewModel.uiState.value.selectedTagId)

        viewModel.onManualNoteChange("买教材")
        assertTrue(viewModel.uiState.value.noteSuggestedTags.isEmpty())
        assertEquals(1L, viewModel.uiState.value.selectedTagId)

        advanceTimeBy(300)
        runCurrent()

        assertEquals(listOf(learning), viewModel.uiState.value.noteSuggestedTags)
        assertEquals(1L, viewModel.uiState.value.selectedTagId)
        assertEquals(1, nlParser.generateCalls)
    }

    @Test
    fun `save with note uses frequency preselect when suggestion not tapped`() = runTest {
        val txRepo = FakeTransactionRepository()
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
            rootTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val viewModel = viewModel(tagRepo, txRepo)
        runCurrent()
        assertEquals(1L, viewModel.uiState.value.selectedTagId)

        viewModel.onDigit('5')
        viewModel.onManualNoteChange("午饭钱")
        viewModel.onSave()
        runCurrent()

        assertEquals(1, txRepo.added.size)
        assertEquals(1L, txRepo.added.single().tagId)
        assertEquals("午饭钱", txRepo.added.single().note)
    }

    @Test
    fun `note suggest skipped when user already selected a tag`() = runTest {
        val standard = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(standard)
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
            rootTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val nlParser = FakeNlParser().apply {
            generateResult = """[{"tag_name":"学习"}]"""
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository(), nlParser)
        runCurrent()

        viewModel.onSelectTag(2L)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)

        viewModel.onManualNoteChange("买教材")
        advanceTimeBy(300)
        runCurrent()

        assertTrue(viewModel.uiState.value.noteSuggestedTags.isEmpty())
        assertEquals(0, nlParser.generateCalls)
    }

    @Test
    fun `refreshSuggestedTags keeps user chosen tag in digital mode`() = runTest {
        val tagRepo = FakeTagRepository().apply {
            recentTags = listOf(tag(1L, "学习"), tag(2L, "社交"))
        }
        val viewModel = viewModel(tagRepo, FakeTransactionRepository())
        runCurrent()

        viewModel.onSelectTag(2L)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)

        tagRepo.recentTags = listOf(tag(3L, "生活"))
        viewModel.refreshSuggestedTags()
        runCurrent()

        assertEquals(listOf(tag(3L, "生活")), viewModel.uiState.value.suggestedTags)
        assertEquals(2L, viewModel.uiState.value.selectedTagId)
    }

    private fun viewModel(
        tagRepo: TagRepository = FakeTagRepository(),
        txRepo: TransactionRepository = FakeTransactionRepository(),
        nlParser: NLTransactionParser = FakeNlParser(),
        accountRepo: AccountRepository = FakeAccountRepository(),
        transferRepo: TransferRepository = FakeTransferRepository(),
        monthlyBudgetEngine: MonthlyBudgetEngine = FakeMonthlyBudgetEngine(),
    ): QuickAddViewModel {
        val add = AddTransactionUseCase(txRepo, FakeReportRepository())
        val vm = QuickAddViewModel(
            accountRepository = accountRepo,
            tagRepository = tagRepo,
            getRecentCategoriesUseCase = GetRecentCategoriesUseCase(tagRepo),
            addTransactionUseCase = add,
            parseNaturalLanguageTransactionUseCase = ParseNaturalLanguageTransactionUseCase(nlParser, tagRepo),
            addParsedTransactionUseCase = AddParsedTransactionUseCase(add),
            recordTransferUseCase = RecordTransferUseCase(transferRepo),
            suggestTagsFromNoteUseCase = SuggestTagsFromNoteUseCase(nlParser, tagRepo),
            monthlyBudgetEngine = monthlyBudgetEngine,
            templateRepository = FakeQuickAddTemplateRepository(),
        )
        vm.refreshSuggestedTags()
        return vm
    }

    /** [MonthlyBudgetEngine] 手写 fake：固定本周还可花，供 Saved 事件断言。 */
    private class FakeMonthlyBudgetEngine(
        private val weeklyRemainingCents: Long = 3_000L,
    ) : MonthlyBudgetEngine {
        override fun observeSnapshot(today: LocalDate): Flow<MonthlyBudgetSnapshot> =
            flowOf(
                MonthlyBudgetSnapshot(
                    monthlyBudgetCents = 10_000L,
                    spentCents = 0L,
                    remainingCents = 10_000L,
                    remainingDays = 10,
                    weeklyQuotaCents = weeklyRemainingCents,
                    spentThisWeekCents = 0L,
                    weeklyRemainingCents = weeklyRemainingCents,
                ),
            )
    }

    private fun tag(id: Long, name: String, parentId: Long? = null) = Tag(id = id, name = name, parentId = parentId)

    private fun account(id: Long, name: String) = Account(id = id, name = name)

    /** [TagRepository] 手写 fake：返回预置的最近/根标签，可配置异常模拟加载失败。 */
    private class FakeTagRepository : TagRepository {
        override fun observeAll(): Flow<List<Tag>> = flowOf(emptyList())

        var treeLoads = 0
        override suspend fun getAll(): List<Tag> {
            treeLoads++
            return super.getAll()
        }

        var recentTags: List<Tag> = emptyList()
        var rootTags: List<Tag> = emptyList()
        var childrenByParent: Map<Long, List<Tag>> = emptyMap()
        var recentError: Throwable? = null
        var addSubTagResult: Long = 0L
        var addSubTagError: Throwable? = null
        val addedSubTags = mutableListOf<Triple<Long, String, String?>>()
        val recentTypeCalls = mutableListOf<TransactionType>()

        override fun observeChildren(parentId: Long?): Flow<List<Tag>> = flowOf(emptyList())

        override suspend fun getChildren(parentId: Long?): List<Tag> =
            if (parentId == null) rootTags else childrenByParent[parentId] ?: emptyList()

        override suspend fun getRecentUsedTags(sinceEpochMillis: Long, type: TransactionType, limit: Int): List<Tag> {
            recentTypeCalls += type
            recentError?.let { throw it }
            return recentTags
        }

        override suspend fun updateSortOrder(tags: List<Tag>) = Unit

        override suspend fun addSubTag(parentId: Long, name: String, icon: String?): Long {
            addSubTagError?.let { throw it }
            addedSubTags += Triple(parentId, name, icon)
            return addSubTagResult
        }

        override suspend fun addRootTag(name: String, icon: String?): Long = 0L

        override suspend fun renameTag(tagId: Long, newName: String) = Unit

        override suspend fun getDeleteImpact(tagId: Long): TagDeleteImpact = TagDeleteImpact(0, 0, emptyList())

        override suspend fun deleteTag(tagId: Long) = Unit

        override suspend fun mergeTags(keepTagId: Long, dropTagId: Long) = Unit
    }

    /** [AccountRepository] 手写 fake：可控账户列表与记忆，记录 saveLastUsed 调用与异常注入。 */
    private class FakeAccountRepository : AccountRepository {

        var accounts: List<Account> = emptyList()
        var loadGate: CompletableDeferred<Unit>? = null
        var loads = 0
        var lastUsedAccountId: Long? = null
        var accountsError: Throwable? = null
        var lastUsedError: Throwable? = null
        var saveLastUsedError: Throwable? = null
        val savedLastUsedIds = mutableListOf<Long?>()

        override fun observeAccounts(): Flow<List<Account>> = flowOf(accounts)

        override suspend fun getAccounts(): List<Account> {
            loads++
            loadGate?.await()
            accountsError?.let { throw it }
            return accounts
        }

        override fun observeBalances(): Flow<List<AccountBalance>> = flowOf(emptyList())

        override suspend fun addAccount(name: String): Long = 0L

        override suspend fun addAccount(name: String, initialBalanceCents: Long): Long = 0L

        override suspend fun renameAccount(id: Long, newName: String) = Unit

        override suspend fun updateAccount(id: Long, newName: String, initialBalanceCents: Long) = Unit

        override suspend fun getDeleteImpact(id: Long): AccountDeleteImpact = AccountDeleteImpact(0)

        override suspend fun deleteAccount(id: Long) = Unit

        override fun observeLastUsedAccountId(): Flow<Long?> {
            lastUsedError?.let { throw it }
            return flowOf(lastUsedAccountId)
        }

        override suspend fun saveLastUsedAccountId(id: Long?) {
            saveLastUsedError?.let { throw it }
            savedLastUsedIds += id
        }

        override suspend fun updateInitialBalance(accountId: Long, cents: Long) = Unit
    }

    /** [TransactionRepository] 手写 fake：记录 add 入参，可选经 [addGate] 挂起模拟慢写或抛错。 */
    private class FakeTransactionRepository : TransactionRepository {

        val added = mutableListOf<Transaction>()
        var nextId: Long = 0L
        var addGate: CompletableDeferred<Long>? = null
        var addError: Throwable? = null

        override suspend fun add(transaction: Transaction): Long {
            addError?.let { throw it }
            added += transaction
            addGate?.let { return it.await() }
            return nextId
        }

        override suspend fun delete(transactionId: Long) = Unit

        override fun observeExpenseSumBetween(startInclusiveMs: Long, endExclusiveMs: Long): Flow<Long> = flowOf(0L)
        override fun observeIncomeSumExcludingTagBetween(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
            excludedTagName: String,
        ): Flow<Long> = flowOf(0L)

        override fun observeHeldCents(): Flow<Long> = flowOf(0L)

        override suspend fun getWindowTotals(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
        ): WindowTotals = WindowTotals(0L, 0L)

        override suspend fun getExpenseByCategory(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
        ): List<CategoryExpense> = emptyList()

        override fun observeRecent(limit: Int): Flow<List<RecentTransaction>> = flowOf(emptyList())

        override fun observeFiltered(
            startInclusiveMs: Long?,
            endExclusiveMs: Long?,
            tagIds: List<Long>,
            noteKeyword: String?,
            accountFilter: AccountFilter,
            limit: Int,
            type: com.expfal.yunayu.domain.model.TransactionType?,
            uncategorizedOnly: Boolean,
        ): Flow<List<RecentTransaction>> = flowOf(emptyList())

        override fun observeUncategorizedCount(): Flow<Int> = flowOf(0)

        override suspend fun getUncategorized(): List<RecentTransaction> = emptyList()

        override suspend fun assignTags(assignments: Map<Long, List<Long>>) = Unit

        override suspend fun getOccurredAtsByTagIds(tagIds: List<Long>): List<Long> = emptyList()

        override suspend fun getById(id: Long): Transaction? = null

        override suspend fun updateTransaction(transaction: Transaction) = Unit

        override suspend fun countUncategorizedBetween(startInclusiveMs: Long, endExclusiveMs: Long): Int = 0

        override suspend fun getMaxExpenseCentsBetween(startInclusiveMs: Long, endExclusiveMs: Long): Long? = null

        override suspend fun getBetween(startInclusiveMs: Long, endExclusiveMs: Long): List<RecentTransaction> = emptyList()
    }

    /** [TransferRepository] 手写 fake：记录转账插入与删除调用。 */
    private class FakeTransferRepository : TransferRepository {

        val inserted = mutableListOf<Transfer>()
        var nextId: Long = 0L
        val deletedIds = mutableListOf<Long>()

        override fun observeTransfers(): Flow<List<Transfer>> = flowOf(emptyList())

        override fun observeFiltered(
            startInclusiveMs: Long?,
            endExclusiveMs: Long?,
            limit: Int,
        ): Flow<List<Transfer>> = flowOf(emptyList())

        override suspend fun getById(id: Long): Transfer? = null

        override suspend fun updateTransfer(transfer: Transfer) = Unit

        override suspend fun insertTransfer(transfer: Transfer): Long {
            inserted += transfer
            return nextId
        }

        override suspend fun deleteById(id: Long) {
            deletedIds += id
        }
    }

    private class FakeReportRepository : com.expfal.yunayu.domain.repository.ReportRepository {
        override fun observeByType(type: com.expfal.yunayu.domain.report.model.ReportPeriodType) =
            kotlinx.coroutines.flow.flowOf(emptyList<com.expfal.yunayu.domain.report.model.Report>())

        override suspend fun getByKey(
            periodType: com.expfal.yunayu.domain.report.model.ReportPeriodType,
            periodKey: String,
        ): com.expfal.yunayu.domain.report.model.Report? = null

        override suspend fun upsert(report: com.expfal.yunayu.domain.report.model.Report) = Unit

        override suspend fun invalidateWhereWindowContains(epochMillis: Long) = Unit
    }

    /** [NLTransactionParser] 手写 fake：可控可用性与返回，用于 NL 解析路径。 */
    private class FakeNlParser : NLTransactionParser {
        var available: Boolean = true
        var generateResult: String? = "{}"
        var generateThrows: Throwable? = null
        var generateGate: CompletableDeferred<String>? = null
        var generateCalls: Int = 0

        override suspend fun isAvailable(): Boolean = available

        override suspend fun generate(systemInstruction: String, userText: String): String? {
            generateCalls++
            generateThrows?.let { throw it }
            generateGate?.let { return it.await() }
            return generateResult
        }
    }
}

private class FakeQuickAddTemplateRepository : com.expfal.yunayu.domain.repository.QuickAddTemplateRepository {
    private val templates = kotlinx.coroutines.flow.MutableStateFlow(emptyList<com.expfal.yunayu.domain.model.QuickAddTemplate>())
    override fun observeAll() = templates
    override suspend fun upsert(template: com.expfal.yunayu.domain.model.QuickAddTemplate): Long {
        val id = if (template.id == 0L) (templates.value.maxOfOrNull { it.id } ?: 0L) + 1 else template.id
        templates.value = templates.value.filterNot { it.id == id } + template.copy(id = id)
        return id
    }
    override suspend fun delete(id: Long) {
        templates.value = templates.value.filterNot { it.id == id }
    }
}

/** 将 [Dispatchers.Main] 替换为测试调度器，使 [androidx.lifecycle.viewModelScope] 可运行于 JVM 单测。 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    private val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : BeforeEachCallback, AfterEachCallback {

    override fun beforeEach(context: ExtensionContext?) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun afterEach(context: ExtensionContext?) {
        Dispatchers.resetMain()
    }
}
