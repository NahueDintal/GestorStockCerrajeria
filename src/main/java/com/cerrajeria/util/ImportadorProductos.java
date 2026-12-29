package com.cerrajeria.util;

import com.cerrajeria.dao.CategoriaDAO;
import com.cerrajeria.dao.ConexionDB;
import com.cerrajeria.dao.ProductoDAO;
import com.cerrajeria.model.Categoria;
import com.cerrajeria.model.Producto;
import com.cerrajeria.model.Proveedor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class ImportadorProductos {

  private static final Logger LOG = LoggerFactory.getLogger(ImportadorProductos.class);

  public static class Resultado {
    public int insertados, saltados, errores;
    public List<String> motivos = new ArrayList<>();

    @Override
    public String toString() {
      StringBuilder sb = new StringBuilder();
      sb.append("✅ Insertados: ").append(insertados).append("\n");
      sb.append("⏭ Saltados: ").append(saltados).append("\n");
      sb.append("❌ Errores: ").append(errores);
      if (!motivos.isEmpty()) {
        sb.append("\n\nPrimeros motivos:\n");
        int max = Math.min(5, motivos.size());
        for (int i = 0; i < max; i++) {
          sb.append("• ").append(motivos.get(i)).append("\n");
        }
      }
      return sb.toString();
    }
  }

  /**
   * Importa productos desde un CSV.
   * El precio de venta se calcula con los porcentajes del proveedor.
   */
  public static Resultado importar(File csv, Proveedor proveedor) throws Exception {
    LOG.info("Importación CSV iniciada: archivo='{}', proveedor='{}'",
        csv.getName(), proveedor.getNombre());
    Resultado r = new Resultado();
    Map<String, Integer> categorias = asegurarCategorias();

    double factor = (1 + proveedor.getIvaPorcentaje() / 100.0)
        * (1 + proveedor.getMarkupPorcentaje() / 100.0);
    LOG.info("Proveedor '{}': IVA={}%, markup={}% -> factor={}",
        proveedor.getNombre(), proveedor.getIvaPorcentaje(),
        proveedor.getMarkupPorcentaje(), String.format("%.3f", factor));

    Set<String> modelosExistentes = new HashSet<>();
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(
            "SELECT modelo FROM producto WHERE modelo IS NOT NULL");
        ResultSet rs = ps.executeQuery()) {
      while (rs.next())
        modelosExistentes.add(rs.getString(1));
    }
    LOG.info("Modelos ya en base: {}", modelosExistentes.size());

    List<String> lineas = new ArrayList<>();
    try (BufferedReader br = new BufferedReader(new InputStreamReader(
        new FileInputStream(csv), StandardCharsets.UTF_8))) {
      String l;
      while ((l = br.readLine()) != null)
        lineas.add(l);
    }
    LOG.debug("Archivo leído: {} líneas totales", lineas.size());
    String sep = detectarSeparador(lineas);
    LOG.info("Separador detectado: '{}'", sep);

    boolean enDatos = false;
    int fila = 0;
    for (String linea : lineas) {
      fila++;
      if (linea.isBlank())
        continue;

      if (!enDatos) {
        String low = linea.toLowerCase();
        if (low.contains("descrip. del grupo")
            || low.contains("cod. articulo")
            || low.contains("cód. artículo")
            || low.contains("descrip. del articulo")
            || low.contains("descrip. del artículo")) {
          enDatos = true;
          LOG.info("Encabezado detectado en línea {}", fila);
        }
        continue;
      }

      String[] p = parseCSV(linea, sep);
      if (p.length < 6) {
        r.saltados++;
        String motivo = "Línea " + fila + ": solo " + p.length + " columnas";
        LOG.debug("Saltada {}", motivo);
        if (r.motivos.size() < 10)
          r.motivos.add(motivo);
        continue;
      }

      try {
        String catNombre = p[0].trim();
        String modelo = p[1].trim();
        String nombre = p[2].trim();
        double costo = parsePrecio(p[3]);
        double venta = proveedor.calcularPrecioVenta(costo);

        if (nombre.isEmpty()) {
          r.saltados++;
          String motivo = "Línea " + fila + ": nombre vacío";
          LOG.debug("Saltada {}", motivo);
          if (r.motivos.size() < 10)
            r.motivos.add(motivo);
          continue;
        }
        if (modelo.isEmpty()) {
          modelo = "S/M-" + fila;
          LOG.debug("Línea {} sin modelo, asignado '{}'", fila, modelo);
        }
        if (modelosExistentes.contains(modelo)) {
          r.saltados++;
          String motivo = "Línea " + fila + ": modelo ya existe (" + modelo + ")";
          LOG.debug("Saltada {}", motivo);
          if (r.motivos.size() < 10)
            r.motivos.add(motivo);
          continue;
        }

        Producto prod = new Producto();
        prod.setNombre(nombre);
        prod.setModelo(modelo);
        prod.setCategoria(new Categoria(
            categorias.getOrDefault(catNombre.toLowerCase(), 10),
            catNombre));
        prod.setPrecioCosto(costo);
        prod.setPrecioVenta(venta);
        prod.setStock(0);
        prod.setStockMinimo(0);
        prod.setActivo(true);
        prod.setFechaAlta(LocalDate.now());
        prod.setProveedor(proveedor.getNombre());

        new ProductoDAO().insertar(prod);
        modelosExistentes.add(modelo);
        r.insertados++;
        LOG.debug("Insertado producto '{}' (modelo={}, costo={}, venta={})",
            nombre, modelo, costo, venta);

        if (r.insertados % 100 == 0)
          LOG.info("Progreso CSV: {} productos insertados", r.insertados);

      } catch (Exception e) {
        r.errores++;
        String motivo = "Línea " + fila + ": " + e.getMessage();
        LOG.error("Error en línea {}: {}", fila, e.getMessage(), e);
        if (r.motivos.size() < 10)
          r.motivos.add(motivo);
      }
    }
    LOG.info("Importación CSV finalizada: {} insertados, {} saltados, {} errores",
        r.insertados, r.saltados, r.errores);
    return r;
  }

  private static String detectarSeparador(List<String> lineas) {
    String[] candidatos = { ";", ",", "\t", "|" };
    String mejor = ";";
    int mejorCuenta = 0;

    for (String linea : lineas) {
      if (linea.isBlank())
        continue;
      if (linea.toLowerCase().contains("descrip")) {
        for (String c : candidatos) {
          int n = linea.split(java.util.regex.Pattern.quote(c), -1).length;
          if (n > mejorCuenta) {
            mejorCuenta = n;
            mejor = c;
          }
        }
      }
    }
    LOG.debug("Detector de separador: '{}' con {} columnas", mejor, mejorCuenta);
    return mejor;
  }

  private static final String[] CATEGORIAS_EXCEL = {
      "DESTRABA PESTILLO", "CERRADURAS PARA BLINDEX",
      "CERRADURAS Y CERROJOS HERMANAD", "CERRADURAS DE SEGURIDAD",
      "CERRADURAS DE INTERIOR", "CERRADURAS PARA MUEBLES",
      "CANDADOS", "CAJA FUERTE Y TESOROS", "CORREDERAS TELESCOPICAS",
      "RUEDAS PORTON", "CONTROLES DE ACCESO", "CAZOLETAS Y PISTONES",
      "ACCESORIOS", "MANIJAS", "MANIJAS HIERRO",
      "PASADORES Y ALDABAS", "SOPORTES", "TIRANTERIA",
      "FIJACION", "GRASAS Y LUBRICANTES", "BISAGRAS Y FALLEBAS",
      "FALLEBAS", "MAQ Y HERR", "TORNILLOS",
      "FRESADOS, C/ALAS P/MECHA", "PAN-FRAMING", "PITONES",
      "TARUGOS GRAMPAS PRECINTOS", "TARUGO PARA PRECINTO Y CLAVO",
      "TARUGO ESPIGA", "TARUGOS PARA YESO", "TARUGOS STANDARD",
      "TARUGOS UNIVERSALES", "PILAS Y BATERIAS", "CHIP",
      "CARCASAS", "LLAVES"
  };

  private static Map<String, Integer> asegurarCategorias() throws SQLException {
    Map<String, Integer> mapa = new HashMap<>();
    for (Categoria c : new CategoriaDAO().listar()) {
      mapa.put(c.getNombre().toLowerCase(), c.getId());
    }
    LOG.debug("Categorías preexistentes en cache: {}", mapa.size());

    try (Connection cn = ConexionDB.getConexion()) {
      int creadas = 0;
      for (String nombre : CATEGORIAS_EXCEL) {
        String key = nombre.toLowerCase();
        if (mapa.containsKey(key))
          continue;

        try (PreparedStatement ps = cn.prepareStatement(
            "INSERT INTO categoria (nombre) VALUES (?)",
            Statement.RETURN_GENERATED_KEYS)) {
          ps.setString(1, nombre);
          ps.executeUpdate();
          try (ResultSet rs = ps.getGeneratedKeys()) {
            rs.next();
            mapa.put(key, rs.getInt(1));
            creadas++;
            LOG.info("Categoría creada: '{}' (id={})", nombre, rs.getInt(1));
          }
        }
      }
      LOG.debug("Categorías nuevas creadas: {}", creadas);
    }
    return mapa;
  }

  private static String[] parseCSV(String linea, String sep) {
    List<String> campos = new ArrayList<>();
    StringBuilder actual = new StringBuilder();
    boolean entreComillas = false;

    for (int i = 0; i < linea.length(); i++) {
      char c = linea.charAt(i);
      if (c == '"') {
        if (entreComillas && i + 1 < linea.length() && linea.charAt(i + 1) == '"') {
          actual.append('"');
          i++;
        } else {
          entreComillas = !entreComillas;
        }
      } else if (!entreComillas && linea.startsWith(sep, i)) {
        campos.add(actual.toString());
        actual.setLength(0);
        i += sep.length() - 1;
      } else {
        actual.append(c);
      }
    }
    campos.add(actual.toString());
    return campos.toArray(new String[0]);
  }

  private static double parsePrecio(String s) {
    if (s == null)
      return 0;
    String original = s;
    s = s.trim().replace("$", "").replace(" ", "");
    if (s.isEmpty())
      return 0;
    if (s.contains(",") && s.contains(".")) {
      s = s.replace(".", "").replace(",", ".");
    } else if (s.contains(",")) {
      s = s.replace(",", ".");
    }
    try {
      return Double.parseDouble(s);
    } catch (NumberFormatException e) {
      LOG.warn("Precio inválido '{}' (original='{}'), usando 0", s, original);
      return 0;
    }
  }
}
