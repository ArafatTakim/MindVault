package com.mindvault.repository;
import java.io.IOException;
import java.util.*;
public interface Repository<T> {
    void save(T item) throws IOException;
    List<T> findAll() throws IOException;
    boolean delete(UUID id) throws IOException;
}
