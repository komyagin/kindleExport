package io.github.komyagin;

import io.github.komyagin.dao.VocabSelection;

import java.io.IOException;
import java.sql.SQLException;

import org.json.simple.parser.ParseException;

/**
 * Экспорт «Важных слов» из Kindle в CSV с определениями.
 *
 * @author Semyon Komyagin
 */
public class KindleExport {

    /**
     * Пути необязательны: {@code vocab.db} [словарь] [куда писать].
     * Без аргументов ведёт себя как раньше — берёт vocab.db, dictionary.json и new.csv
     * из текущей директории.
     */
    public static void main(String[] args) throws IOException, ParseException, SQLException {
        String database = args.length > 0 ? args[0] : "vocab.db";
        String dictionary = args.length > 1 ? args[1] : "dictionary.json";
        String csv = args.length > 2 ? args[2] : "new.csv";

        new VocabSelection(database, dictionary, csv).selectAll();
    }
}
