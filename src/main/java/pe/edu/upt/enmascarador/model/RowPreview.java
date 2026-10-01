package pe.edu.upt.enmascarador.model;

import java.util.ArrayList;
import java.util.List;

/** Vista previa Antes / Después de una tabla para el modo Dry Run (RF012). */
public class RowPreview {

    private final String table;
    private final List<String> columns;
    private final List<String> techniques;
    private final List<List<String>> originalRows = new ArrayList<>();
    private final List<List<String>> maskedRows = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private long totalRows;

    public RowPreview(String table, List<String> columns, List<String> techniques) {
        this.table = table;
        this.columns = columns;
        this.techniques = techniques;
    }

    public void addRow(List<String> original, List<String> masked) {
        originalRows.add(original);
        maskedRows.add(masked);
    }

    public boolean isChanged(int row, int col) {
        String a = originalRows.get(row).get(col);
        String b = maskedRows.get(row).get(col);
        return a == null ? b != null : !a.equals(b);
    }

    /** Matriz de celdas modificadas, para resaltarlas en la vista. */
    public List<List<Boolean>> getChangedMatrix() {
        List<List<Boolean>> m = new ArrayList<>();
        for (int r = 0; r < originalRows.size(); r++) {
            List<Boolean> row = new ArrayList<>();
            for (int c = 0; c < columns.size(); c++) {
                row.add(isChanged(r, c));
            }
            m.add(row);
        }
        return m;
    }

    public String getTable() {
        return table;
    }

    public List<String> getColumns() {
        return columns;
    }

    public List<String> getTechniques() {
        return techniques;
    }

    public List<List<String>> getOriginalRows() {
        return originalRows;
    }

    public List<List<String>> getMaskedRows() {
        return maskedRows;
    }

    public List<String> getNotes() {
        return notes;
    }

    public int getSampleSize() {
        return originalRows.size();
    }

    public long getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(long totalRows) {
        this.totalRows = totalRows;
    }
}
