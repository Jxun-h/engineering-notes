package dev.fieldnotes.excel;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 행을 받는 즉시 쓰고 버린다. 메모리에 남는 것은 윈도 크기만큼뿐이다.
 *
 * <p>주의 두 가지.
 * <ul>
 *   <li>윈도 밖으로 밀려난 행은 <b>다시 읽거나 고칠 수 없다.</b> 뒤에서 앞 행을
 *       손보는 로직이 있으면 이 방식을 못 쓴다.</li>
 *   <li>{@code dispose()} 를 부르지 않으면 임시 파일이 남는다. {@code close()}
 *       만으로는 정리되지 않는다.</li>
 * </ul>
 */
public class StreamingExporter {

    private final int windowSize;

    public StreamingExporter(int windowSize) {
        this.windowSize = windowSize;
    }

    public void export(RowSource source, Path target) throws Exception {
        SXSSFWorkbook wb = new SXSSFWorkbook(windowSize);
        try (OutputStream out = Files.newOutputStream(target)) {

            Sheet sheet = wb.createSheet("data");
            int r = 0;
            for (Object[] row : source) {       // 전체를 모으지 않는다
                Row sr = sheet.createRow(r++);
                for (int c = 0; c < row.length; c++) {
                    sr.createCell(c).setCellValue(String.valueOf(row[c]));
                }
            }
            wb.write(out);

        } finally {
            wb.dispose();                       // 임시 파일 정리
            wb.close();
        }
    }
}
