package dev.fieldnotes.excel;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 흔한 방식. 전 행을 List 로 모은 뒤 XSSF 시트에 쌓는다.
 *
 * <p>메모리를 두 번 잡는다 — 리스트 한 번, 셀 객체 한 번. 둘 다 행 수에 비례한다.
 */
public class EagerExporter {

    public void export(RowSource source, Path target) throws Exception {
        List<Object[]> all = new ArrayList<>();
        for (Object[] row : source) {
            all.add(row);                       // 1차 적재: 전 행이 힙에 남는다
        }

        try (Workbook wb = new XSSFWorkbook();
             OutputStream out = Files.newOutputStream(target)) {

            Sheet sheet = wb.createSheet("data");
            int r = 0;
            for (Object[] row : all) {
                Row sr = sheet.createRow(r++);  // 2차 적재: 셀 하나가 객체 하나다
                for (int c = 0; c < row.length; c++) {
                    sr.createCell(c).setCellValue(String.valueOf(row[c]));
                }
            }
            wb.write(out);
        }
    }
}
