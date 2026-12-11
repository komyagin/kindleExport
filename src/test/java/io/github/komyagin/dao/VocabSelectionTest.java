package io.github.komyagin.dao;

import org.json.simple.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Регрессии на три бага, из-за которых экспорт молча портил результат.
 */
class VocabSelectionTest {

    private static JSONObject dictionary() {
        JSONObject json = new JSONObject();
        json.put("walk", "1. To move along on foot.");
        json.put("desert", "That which is deserved; a barren tract.\nSecond paragraph.");
        json.put("turcoman", "1. A member of a tribe of Turanians. 2. A Turcoman carpet.");
        return json;
    }

    @Test
    void findsDefinitionRegardlessOfCase() {
        // Kindle пишет word ровно так, как слово встретилось в книге.
        assertEquals("1. To move along on foot.", VocabSelection.lookup(dictionary(), "Walk", "walk"));
    }

    @Test
    void fallsBackToStemWhenExactFormIsMissing() {
        // "walked" в словаре нет, есть только лемма.
        assertEquals("1. To move along on foot.", VocabSelection.lookup(dictionary(), "walked", "walk"));
    }

    @Test
    void prefersExactFormOverStem() {
        JSONObject json = dictionary();
        json.put("running", "running definition");
        json.put("run", "run definition");
        assertEquals("running definition", VocabSelection.lookup(json, "running", "run"));
    }

    @Test
    void returnsNullWhenWordIsUnknown() {
        assertNull(VocabSelection.lookup(dictionary(), "zzz", "yyy"));
        assertNull(VocabSelection.lookup(dictionary(), null, null));
    }

    @Test
    void quotesFieldsContainingSeparatorsQuotesOrNewlines() {
        assertEquals("plain", VocabSelection.escape("plain"));
        assertEquals("\"a;b\"", VocabSelection.escape("a;b"));
        assertEquals("\"say \"\"hi\"\"\"", VocabSelection.escape("say \"hi\""));
        assertEquals("\"line\nnext\"", VocabSelection.escape("line\nnext"));
        assertEquals("", VocabSelection.escape(null));
        assertEquals("", VocabSelection.escape(""));
    }

    @Test
    void deduplicatesByStemSoEverySpellingCollapses() {
        assertEquals("desert", VocabSelection.key("desert", "desert"));
        assertEquals("desert", VocabSelection.key("Desert", "desert"));
        assertEquals("desert", VocabSelection.key("deserted", "desert"));
        // леммы может и не быть — тогда дедуплицируем по самой форме
        assertEquals("quux", VocabSelection.key("Quux", null));
        assertEquals("quux", VocabSelection.key("Quux", ""));
    }
}
