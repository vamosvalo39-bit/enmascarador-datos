package pe.edu.upt.enmascarador.model;

import java.util.Arrays;
import java.util.List;

/** Fila leída del origen: nombres de columna y valores en el mismo orden. */
public class DataRow {

    private final List<String> columns;
    private final Object[] values;

    public DataRow(List<String> columns, Object[] values) {
        this.columns = columns;
        this.values = values;
    }

    public DataRow copy() {
        return new DataRow(columns, Arrays.copyOf(values, values.length));
    }

    public List<String> getColumns() {
        return columns;
    }

    public Object get(int index) {
        return values[index];
    }

    public void set(int index, Object value) {
        values[index] = value;
    }

    public Object[] getValues() {
        return values;
    }

    public int size() {
        return values.length;
    }
}
