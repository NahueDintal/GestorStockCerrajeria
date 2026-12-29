package com.cerrajeria.util;

import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TableUtils {

  private static final Logger LOG = LoggerFactory.getLogger(TableUtils.class);

  public static <S> void autoAjustarColumnas(TableView<S> tabla, double anchoMaximo) {
    if (tabla == null || tabla.getColumns().isEmpty()) {
      LOG.warn("autoAjustarColumnas: tabla null o sin columnas, se ignora");
      return;
    }
    LOG.debug("Auto-ajustando {} columnas (ancho max={})",
        tabla.getColumns().size(), anchoMaximo);

    Text medidor = new Text();
    medidor.setFont(Font.font("System", 12));

    for (TableColumn<S, ?> col : tabla.getColumns()) {
      double ancho = medir(medidor, col.getText()) + 28;

      for (S fila : tabla.getItems()) {
        Object valor = col.getCellData(fila);
        if (valor != null) {
          ancho = Math.max(ancho, medir(medidor, valor.toString()) + 28);
        }
      }

      double prefFinal = Math.min(ancho, anchoMaximo);
      col.setPrefWidth(prefFinal);
      LOG.trace("Columna '{}' -> ancho {}", col.getText(), prefFinal);
    }
    LOG.debug("Auto-ajuste completado");
  }

  private static double medir(Text medidor, String texto) {
    if (texto == null || texto.isEmpty())
      return 0;
    medidor.setText(texto);
    return medidor.getLayoutBounds().getWidth();
  }
}
