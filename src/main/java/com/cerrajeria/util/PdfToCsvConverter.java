package com.cerrajeria.util;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PdfToCsvConverter {

  private static final Logger LOG = LoggerFactory.getLogger(PdfToCsvConverter.class);

  // Busca el código en cualquier parte de la línea (ej: P1113248)
  private static final Pattern PATRON_CODIGO = Pattern.compile("(P\\d{6,8})");
  // Busca el precio en cualquier parte de la línea (ej: $ 58.400)
  private static final Pattern PATRON_PRECIO = Pattern.compile("\\$\\s*([\\d\\.]+)");

  public static File convertir(File pdfFile) throws IOException {
    LOG.info("Convirtiendo PDF a CSV: '{}' ({} bytes)",
        pdfFile.getName(), pdfFile.length());
    File csvTemp = File.createTempFile("x28_import_", ".csv");
    LOG.debug("CSV temporal creado en: {}", csvTemp.getAbsolutePath());

    int productosEscritos = 0;
    int paginasProcesadas = 0;

    try (PDDocument document = PDDocument.load(pdfFile);
        FileWriter writer = new FileWriter(csvTemp)) {

      int totalPaginas = document.getNumberOfPages();
      LOG.info("PDF cargado: {} páginas", totalPaginas);

      writer.write("Descrip. del Grupo,Cód. Artículo,Descrip. del Artículo,PCIO,IVA,PUBLICO 50%\n");

      PDFTextStripper stripper = new PDFTextStripper();
      stripper.setSortByPosition(true);

      String categoriaActual = "X-28 ALARMAS";

      String modeloActual = null;
      String codigoActual = null;
      StringBuilder descripcionBuffer = new StringBuilder();
      Double precioActual = null;

      for (int pagina = 1; pagina <= totalPaginas; pagina++) {
        paginasProcesadas++;
        stripper.setStartPage(pagina);
        stripper.setEndPage(pagina);
        String textoPagina = stripper.getText(document);

        String[] lineas = textoPagina.split("\n");
        LOG.debug("Página {}/{}: {} líneas extraídas",
            pagina, totalPaginas, lineas.length);

        for (String linea : lineas) {
          linea = linea.trim();
          if (linea.isEmpty())
            continue;

          if (linea.matches("^[A-ZÁÉÍÓÚÑ\\s\\-]{5,}$") && !linea.contains("$") && !linea.contains("|")
              && linea.length() < 40) {
            if (!linea.contains("LISTA DE PRECIOS") && !linea.contains("RESIDENCIAS") && !linea.contains("ALARMAS")) {
              categoriaActual = linea;
              LOG.debug("Sección detectada en pág {}: '{}'", pagina, categoriaActual);
            }
            continue;
          }

          Matcher mCodigo = PATRON_CODIGO.matcher(linea);
          Matcher mPrecio = PATRON_PRECIO.matcher(linea);

          boolean tieneCodigo = mCodigo.find();
          boolean tienePrecio = mPrecio.find();

          if (tieneCodigo) {
            if (modeloActual != null && precioActual != null) {
              escribirProducto(writer, categoriaActual, codigoActual, modeloActual,
                  descripcionBuffer.toString(), precioActual);
              productosEscritos++;
            }

            codigoActual = mCodigo.group(1);

            String antesDelCodigo = linea.substring(0, mCodigo.start()).trim();
            antesDelCodigo = antesDelCodigo.replace("|", "").trim();
            modeloActual = antesDelCodigo.isEmpty() ? codigoActual : antesDelCodigo;

            descripcionBuffer.setLength(0);
            precioActual = null;

            if (tienePrecio) {
              String precioStr = mPrecio.group(1).replace(".", "");
              try {
                precioActual = Double.parseDouble(precioStr);
              } catch (NumberFormatException e) {
                LOG.warn("Precio inválido en pág {}: '{}'", pagina, precioStr);
              }
            } else {
              String despuesDelCodigo = linea.substring(mCodigo.end()).trim();
              despuesDelCodigo = despuesDelCodigo.replaceAll("(MANUAL DIGITAL|MPXH|PS|\\b\\d+\\s*pts?\\.?)\\s*", "")
                  .trim();
              if (!despuesDelCodigo.isEmpty()) {
                descripcionBuffer.append(despuesDelCodigo).append(" ");
              }
            }
          } else if (tienePrecio && modeloActual != null) {
            String precioStr = mPrecio.group(1).replace(".", "");
            try {
              precioActual = Double.parseDouble(precioStr);
            } catch (NumberFormatException e) {
              LOG.warn("Precio inválido en pág {}: '{}'", pagina, precioStr);
            }

            String antesDelPrecio = linea.substring(0, mPrecio.start()).trim();
            antesDelPrecio = antesDelPrecio.replaceAll("\\b\\d+\\s*pts?\\.?\\s*", "").trim();
            if (!antesDelPrecio.isEmpty()) {
              descripcionBuffer.append(antesDelPrecio).append(" ");
            }
          } else if (modeloActual != null) {
            if (!linea.matches("^\\d+\\s*pts?\\.?.*$")) {
              descripcionBuffer.append(linea).append(" ");
            }
          }
        }
      }

      if (modeloActual != null && precioActual != null) {
        escribirProducto(writer, categoriaActual, codigoActual, modeloActual,
            descripcionBuffer.toString(), precioActual);
        productosEscritos++;
      }
    } catch (Exception e) {
      LOG.error("Error convirtiendo PDF '{}' a CSV", pdfFile.getName(), e);
      throw e;
    }
    LOG.info("Conversión PDF->CSV finalizada: {} páginas, {} productos escritos en '{}'",
        paginasProcesadas, productosEscritos, csvTemp.getName());
    return csvTemp;
  }

  private static void escribirProducto(FileWriter writer, String categoria, String codigo, String modelo,
      String descripcion, double precio) throws IOException {
    String descFinal = descripcion.trim().replaceAll("\\s+", " ").replace(",", " ").replace("\"", "");

    String nombreCompleto = modelo + (descFinal.isEmpty() ? "" : " - " + descFinal);

    if (nombreCompleto.length() > 100) {
      nombreCompleto = nombreCompleto.substring(0, 97) + "...";
    }

    writer.write(String.format("%s,%s,\"%s\",%.2f,0,0\n",
        categoria, codigo, nombreCompleto, precio));

    LOG.trace("Producto escrito en CSV: cat='{}' cod='{}' nombre='{}' precio={}",
        categoria, codigo, nombreCompleto, precio);
  }
}
