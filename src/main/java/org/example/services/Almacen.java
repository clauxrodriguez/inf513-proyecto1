package org.example.services;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * Carpeta donde se guardan los PDF de los documentos y los expedientes compilados (RF-05).
 * Se configura con almacen.dir en config.properties (por defecto ./almacen).
 * En la base de datos se guardan rutas relativas a esta carpeta.
 */
public class Almacen {

    private final Path base;

    public Almacen() {
        Properties props = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream("config.properties")) {
            if (input != null) {
                props.load(input);
            }
        } catch (IOException e) {
            System.out.println("No se pudo leer config.properties para el almacen: " + e.getMessage());
        }
        this.base = Paths.get(props.getProperty("almacen.dir", "almacen")).toAbsolutePath().normalize();
    }

    public Almacen(Path base) {
        this.base = base.toAbsolutePath().normalize();
    }

    public void guardar(String rutaRelativa, byte[] contenido) throws IOException {
        Path destino = resolver(rutaRelativa);
        Files.createDirectories(destino.getParent());
        Path temporal = destino.resolveSibling(destino.getFileName() + ".tmp");
        Files.write(temporal, contenido);
        Files.move(temporal, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }

    public byte[] leer(String rutaRelativa) throws IOException {
        return Files.readAllBytes(resolver(rutaRelativa));
    }

    public boolean existe(String rutaRelativa) {
        return rutaRelativa != null && Files.isRegularFile(resolver(rutaRelativa));
    }

    public void eliminar(String rutaRelativa) {
        if (rutaRelativa == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolver(rutaRelativa));
        } catch (IOException e) {
            System.out.println("No se pudo eliminar " + rutaRelativa + ": " + e.getMessage());
        }
    }

    // Las rutas las arma el sistema, pero se impide salir de la carpeta base por si acaso
    private Path resolver(String rutaRelativa) {
        Path ruta = base.resolve(rutaRelativa).normalize();
        if (!ruta.startsWith(base)) {
            throw new IllegalArgumentException("Ruta de archivo no permitida: " + rutaRelativa);
        }
        return ruta;
    }
}
