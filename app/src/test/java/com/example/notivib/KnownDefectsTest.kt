package com.example.notivib

import com.example.notivib.domain.model.parseKeywords
import com.example.notivib.domain.usecase.ImportRulesUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/** Reproductions of audit findings that are not fixed yet. Remove [Ignore] together with the fix. */
@Ignore("open audit findings")
class KnownDefectsTest {

    @Test
    fun importRejectsAKeywordFieldThatSilentlyBecomesMatchEverything() = runBlocking {
        assertTrue(parseKeywords("|||").isEmpty())
        val json = """[{"id":"x","targetPackage":"ANY","keyword":"|||","startTimeMinute":0,"endTimeMinute":0}]"""
        assertTrue(ImportRulesUseCase(FakeRuleRepository(emptyList())).preview(json).isFailure)
    }
}
