package com.cerrajeria.util;

import javafx.scene.Scene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.prefs.Preferences;

public class Tema {

    private static final Logger LOG = LoggerFactory.getLogger(Tema.class);

    public enum Modo { CLARO, OSCURO }

    private static final Preferences PREFS =
            Preferences.userNodeForPackage(Tema.class);
    private static final String KEY = "tema";

    private static Modo actual = leerPreferencia();

    static {
        LOG.info("Tema inicial cargado desde preferencias: {}", actual);
    }

    private static Modo leerPreferencia() {
        try {
            return Modo.valueOf(PREFS.get(KEY, "CLARO"));
        } catch (IllegalArgumentException e) {
            LOG.warn("Valor de tema inválido en preferencias, usando CLARO", e);
            return Modo.CLARO;
        }
    }

    public static Modo getActual() { return actual; }

    public static void aplicar(Scene scene, Modo modo) {
        if (scene == null) {
            LOG.warn("aplicar() invocado con scene null, se ignora");
            return;
        }
        LOG.info("Aplicando tema: {}", modo);
        actual = modo;

        scene.getStylesheets().clear();

        String archivo = (modo == Modo.OSCURO) ? "/css/dark.css" : "/css/light.css";
        URL url = Tema.class.getResource(archivo);
        if (url != null) {
            scene.getStylesheets().add(url.toExternalForm());
            LOG.debug("CSS aplicado: {}", archivo);
        } else {
            LOG.error("No se encontró el CSS: {} (revisá el classpath)", archivo);
        }

        PREFS.put(KEY, modo.name());
        LOG.debug("Preferencia de tema persistida: {}", modo.name());
    }

    /** Aplica el tema recordado en la primera carga. */
    public static void aplicarActual(Scene scene) {
        LOG.debug("Aplicando tema recordado al inicio");
        aplicar(scene, actual);
    }

    public static void alternar(Scene scene) {
        Modo nuevo = (actual == Modo.CLARO) ? Modo.OSCURO : Modo.CLARO;
        LOG.info("Alternando tema: {} -> {}", actual, nuevo);
        aplicar(scene, nuevo);
    }
}
