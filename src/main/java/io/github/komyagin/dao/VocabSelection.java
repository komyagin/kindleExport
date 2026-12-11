package io.github.komyagin.dao;

import io.github.komyagin.util.ConnectionFactory;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.json.simple.parser.ParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Экспортирует просмотренные в Kindle слова из {@code vocab.db} в CSV с определениями.
 * Класс — фасад: {@link #export()} собирает вместе чтение словаря, запрос к базе
 * и запись файла, а каждая операция вынесена в отдельный метод.
 */
public class VocabSelection {

    private static final Logger LOGGER = LoggerFactory.getLogger(VocabSelection.class);

    public static final String DEFAULT_DATABASE = "vocab.db";
    public static final String DEFAULT_DICTIONARY = "dictionary.json";
    public static final String DEFAULT_CSV = "new.csv";

    /** Разделитель полей в CSV. */
    private static final char SEPARATOR = ';';

    private static final String CSV_HEADER = "word;stem;definition;book;context";

    private static final String SELECT_LOOKUPS = "SELECT\n"
            + "    WORDS.word,\n"
            + "    WORDS.stem,\n"
            + "    LOOKUPS.usage,\n"
            + "    BOOK_INFO.title AS book_title\n"
            + "FROM LOOKUPS\n"
            + "         INNER JOIN WORDS on WORDS.id=LOOKUPS.word_key\n"
            + "         INNER JOIN BOOK_INFO on LOOKUPS.book_key=BOOK_INFO.id\n"
            + "ORDER BY WORDS.stem, LOOKUPS.timestamp";

    private final String databasePath;
    private final String dictionaryPath;
    private final String csvPath;

    public VocabSelection() {
        this(DEFAULT_DATABASE, DEFAULT_DICTIONARY, DEFAULT_CSV);
    }

    public VocabSelection(String databasePath, String dictionaryPath, String csvPath) {
        this.databasePath = databasePath;
        this.dictionaryPath = dictionaryPath;
        this.csvPath = csvPath;
    }

    /**
     * Полный цикл экспорта: словарь, база, CSV.
     */
    public void export() throws IOException, ParseException, SQLException {
        LOGGER.info("Словарь: {}", dictionaryPath);
        JSONObject dictionary = loadDictionary();

        // Writer обязательно в try-with-resources: без close() последние ~8 КБ вывода
        // оставались в буфере StreamEncoder и молча терялись.
        try (Connection conn = ConnectionFactory.getConnection(databasePath);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(SELECT_LOOKUPS);
             Writer csv = Files.newBufferedWriter(Paths.get(csvPath), StandardCharsets.UTF_8)) {

            csv.write(CSV_HEADER);
            csv.write('\n');
            ExportResult result = exportLookups(rs, dictionary, csv);
            csv.flush();

            report(result);
        }
    }

    /**
     * Проходит результат запроса и пишет по строке на каждую уникальную лемму.
     */
    private ExportResult exportLookups(ResultSet rs, JSONObject dictionary, Writer csv)
            throws SQLException, IOException {
        Set<String> seen = new HashSet<>();
        Set<String> missing = new LinkedHashSet<>();
        int exported = 0;

        while (rs.next()) {
            String word = rs.getString("word");
            String stem = rs.getString("stem");

            // Kindle заводит отдельную строку в WORDS на каждое написание,
            // поэтому без дедупликации по лемме слово повторялось бы N раз.
            if (!seen.add(key(word, stem))) {
                continue;
            }

            String definition = lookup(dictionary, word, stem);
            if (definition == null) {
                missing.add(word);
                continue;
            }

            writeRow(csv, word, stem, definition, rs.getString("book_title"), rs.getString("usage"));
            exported++;
        }
        return new ExportResult(exported, missing);
    }

    private void report(ExportResult result) {
        System.out.println("Экспортировано слов: " + result.exported() + " -> " + csvPath);
        if (result.missing().isEmpty()) {
            return;
        }
        LOGGER.warn("Слов без определения в словаре: {} — {}",
                result.missing().size(), result.missing());
    }

    /**
     * Результат прохода по выборке.
     *
     * @param exported сколько слов записано
     * @param missing  слова без определения
     */
    private record ExportResult(int exported, Set<String> missing) {
    }

    /**
     * Ключ дедупликации: лемма, а если её нет — сама форма слова.
     */
    static String key(String word, String stem) {
        String value = stem != null && !stem.isEmpty() ? stem : word;
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    /**
     * Ищет определение. Ключи словаря хранятся в нижнем регистре, а Kindle пишет
     * {@code word} ровно так, как слово встретилось в книге ("Anopheles"), поэтому
     * сравниваем по регистронезависимому ключу и сначала пробуем точную форму,
     * а потом лемму (для "walked" определение есть только у "walk").
     *
     * @return определение или {@code null}, если слова в словаре нет
     */
    static String lookup(JSONObject dictionary, String word, String stem) {
        for (String candidate : new String[]{word, stem}) {
            if (candidate == null || candidate.isEmpty()) {
                continue;
            }
            Object value = dictionary.get(candidate.toLowerCase(Locale.ROOT));
            if (value instanceof String && !((String) value).isEmpty()) {
                return (String) value;
            }
        }
        return null;
    }

    /**
     * Словарь весит ~22 МБ в UTF-8, поэтому читаем явно через UTF-8:
     * {@code new FileReader(...)} берёт кодировку платформы и на Windows
     * в cp1251 читает файл мусором.
     */
    private JSONObject loadDictionary() throws IOException, ParseException {
        Path path = Paths.get(dictionaryPath);
        if (!Files.isRegularFile(path)) {
            throw new FileNotFoundException("Словарь не найден: " + dictionaryPath
                    + ". Получите его скриптом scripts/download-dictionary.sh");
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return (JSONObject) new JSONParser().parse(reader);
        }
    }

    /**
     * Одна строка CSV. Определения Webster содержат {@code ;}, переводы строк и
     * кавычки, поэтому без экранирования одна запись разъезжалась на несколько строк.
     */
    private static void writeRow(Writer csv, String... fields) throws IOException {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                csv.write(SEPARATOR);
            }
            csv.write(escape(fields[i]));
        }
        csv.write('\n');
    }

    static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needsQuotes = value.indexOf(SEPARATOR) >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
