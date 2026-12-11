package io.github.komyagin;

import io.github.komyagin.dao.VocabSelection;
import org.json.simple.parser.ParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.sql.SQLException;

/**
 * Экспорт «Важных слов» из Kindle в CSV с определениями.
 *
 * @author Semyon Komyagin
 */
public class KindleExport {

    private static final Logger LOGGER = LoggerFactory.getLogger(KindleExport.class);

    private static final int EXIT_OK = 0;
    private static final int EXIT_DATABASE = 1;
    private static final int EXIT_DICTIONARY = 2;
    private static final int EXIT_OUTPUT = 3;
    private static final int EXIT_MISSING_FILE = 4;

    /**
     * Пути необязательны: {@code vocab.db} [словарь] [куда писать].
     * Без аргументов берёт vocab.db, dictionary.json и new.csv из текущей директории.
     *
     * <p>Наружу из main ничего не пробрасывается: каждый сбой перехвачен своим
     * блоком, объяснён пользователю и отмечен своим кодом возврата.
     */
    public static void main(String[] args) {
        String database = args.length > 0 ? args[0] : VocabSelection.DEFAULT_DATABASE;
        String dictionary = args.length > 1 ? args[1] : VocabSelection.DEFAULT_DICTIONARY;
        String csv = args.length > 2 ? args[2] : VocabSelection.DEFAULT_CSV;

        System.exit(export(database, dictionary, csv));
    }

    private static int export(String database, String dictionary, String csv) {
        VocabSelection selection = new VocabSelection(database, dictionary, csv);
        try {
            selection.export();
            return EXIT_OK;
        } catch (SQLException e) {
            LOGGER.error("Не удалось прочитать базу {}. Проверьте, что файл скопирован "
                    + "с ридера как <Kindle>/system/vocab.db: {}", database, e.getMessage(), e);
            return EXIT_DATABASE;
        } catch (ParseException e) {
            LOGGER.error("Не удалось разобрать словарь {}. Файл должен быть JSON-ом "
                    + "вида {{\"слово\": \"определение\"}}: {}", dictionary, e.getMessage(), e);
            return EXIT_DICTIONARY;
        } catch (FileNotFoundException e) {
            LOGGER.error("Файл не найден: {}", e.getMessage());
            return EXIT_MISSING_FILE;
        } catch (IOException e) {
            LOGGER.error("Не удалось прочитать словарь или записать {}. Проверьте пути "
                    + "и права на запись: {}", csv, e.getMessage(), e);
            return EXIT_OUTPUT;
        }
    }
}
