package com.viper.engine;
import java.util.Iterator;
public interface CloseableIterator<T> extends Iterator<T>, AutoCloseable {
    @Override void close();
    static void closeIterator(Iterator<?> iterator) {
        if (iterator instanceof AutoCloseable c) {
            try { c.close(); } catch (Exception e) { throw new IllegalStateException("Closing payload source", e); }
        }
    }
}
