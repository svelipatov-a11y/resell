package ru.perekup.core;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Атомарное сохранение состояния: сначала временный файл, потом переименование. */
public final class Storage {
    private static final Gson GSON = new Gson();
    private Storage() {}

    public static State load(Path path) throws IOException {
        if (!Files.exists(path)) return new State();
        State s = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), State.class);
        if (s == null) throw new IOException("Повреждён файл " + path);
        return s;
    }

    public static void save(Path path, State state) throws IOException {
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(tmp, GSON.toJson(state), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
