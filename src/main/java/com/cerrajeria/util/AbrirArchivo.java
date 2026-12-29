package com.cerrajeria.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

public final class AbrirArchivo {
    private static final Logger LOG = LoggerFactory.getLogger(AbrirArchivo.class);

    private AbrirArchivo() {}

    /** Abre un archivo con el visor por defecto del SO, sin usar AWT. */
    public static void abrir(File archivo) {
        if (archivo == null) {
            LOG.warn("abrir() invocado con archivo null");
            return;
        }
        if (!archivo.exists()) {
            LOG.warn("No se abre '{}': no existe", archivo.getAbsolutePath());
            return;
        }
        LOG.info("Abriendo archivo con visor del SO: {}", archivo.getAbsolutePath());

        Thread t = new Thread(() -> {
            try {
                String os = System.getProperty("os.name").toLowerCase();
                LOG.debug("SO detectado: {}", os);
                ProcessBuilder pb;
                if (os.contains("win")) {
                    pb = new ProcessBuilder("cmd", "/c", "start", "",
                            archivo.getAbsolutePath());
                } else if (os.contains("mac")) {
                    pb = new ProcessBuilder("open", archivo.getAbsolutePath());
                } else {
                    pb = new ProcessBuilder("xdg-open", archivo.getAbsolutePath());
                }
                pb.redirectErrorStream(true);
                pb.start();
                LOG.debug("Proceso de apertura lanzado OK");
            } catch (Exception ex) {
                LOG.error("Error al abrir archivo '{}'", archivo.getAbsolutePath(), ex);
            }
        }, "abrir-archivo");
        t.setDaemon(true);
        t.start();
    }
}
