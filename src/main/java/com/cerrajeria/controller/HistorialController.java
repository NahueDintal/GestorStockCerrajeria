package com.cerrajeria.controller;

import com.cerrajeria.dao.PresupuestoDAO;
import com.cerrajeria.model.ItemPresupuesto;
import com.cerrajeria.model.Presupuesto;
import com.cerrajeria.util.AbrirArchivo;
import com.cerrajeria.util.PresupuestoPDF;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.time.format.DateTimeFormatter;

public class HistorialController {

  private static final Logger LOG = LoggerFactory.getLogger(HistorialController.class);
  private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  @FXML private TextField txtBuscar;
  @FXML private Button btnVer, btnPDF, btnEliminar, btnRefrescar;
  @FXML private TableView<Presupuesto> tabla;
  @FXML private TableColumn<Presupuesto, Integer> colNumero;
  @FXML private TableColumn<Presupuesto, String> colFecha, colCliente, colTelefono;
  @FXML private TableColumn<Presupuesto, Double> colTotal;

  private final PresupuestoDAO dao = new PresupuestoDAO();
  private ObservableList<Presupuesto> datos;

  @FXML
  public void initialize() {
    LOG.info("Inicializando HistorialController");
    colNumero.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getNumero()));
    colFecha.setCellValueFactory(c -> new SimpleStringProperty(
        c.getValue().getFecha().format(FMT)));
    colCliente.setCellValueFactory(c -> new SimpleStringProperty(
        c.getValue().getClienteNombre()));
    colTelefono.setCellValueFactory(c -> new SimpleStringProperty(
        c.getValue().getClienteTelefono()));
    colTotal.setCellValueFactory(c -> new SimpleObjectProperty<>(
        c.getValue().getTotal()));
    colTotal.setCellFactory(col -> new TableCell<>() {
      @Override
      protected void updateItem(Double v, boolean empty) {
        super.updateItem(v, empty);
        setText(empty || v == null ? null : String.format("$%.2f", v));
      }
    });

    tabla.setRowFactory(tv -> {
      TableRow<Presupuesto> row = new TableRow<>();
      row.setOnMouseClicked(ev -> {
        if (ev.getClickCount() == 2 && !row.isEmpty()) {
          LOG.debug("Doble clic en fila del historial -> ver()");
          ver();
        }
      });
      return row;
    });

    txtBuscar.textProperty().addListener((o, a, b) -> {
      LOG.debug("Filtro de búsqueda cambiado: '{}'", b);
      filtrar();
    });
    cargar();
  }

  private void cargar() {
    try {
      LOG.info("Cargando historial de presupuestos...");
      datos = FXCollections.observableArrayList(dao.listar());
      tabla.setItems(datos);
      LOG.info("Historial cargado: {} presupuestos", datos.size());
    } catch (Exception e) {
      LOG.error("Error al cargar historial", e);
    }
  }

  private void filtrar() {
    try {
      String q = txtBuscar.getText();
      LOG.debug("Aplicando filtro: '{}'", q);
      datos = FXCollections.observableArrayList(
          (q == null || q.isBlank()) ? dao.listar() : dao.buscar(q));
      tabla.setItems(datos);
      LOG.debug("Filtro aplicado: {} resultados", datos.size());
    } catch (Exception e) {
      LOG.error("Error al filtrar historial", e);
    }
  }

  @FXML
  private void ver() {
    Presupuesto sel = tabla.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("ver() invocado sin selección");
      return;
    }
    LOG.info("Ver presupuesto N° {}", sel.getNumero());
    try {
      Presupuesto full = dao.buscarPorId(sel.getId());
      if (full == null) {
        LOG.warn("Presupuesto id={} no encontrado en BD", sel.getId());
        return;
      }

      StringBuilder sb = new StringBuilder();
      sb.append("Presupuesto N° ").append(full.getNumero()).append("\n");
      sb.append("Fecha: ").append(full.getFecha().format(FMT)).append("\n");
      sb.append("Cliente: ").append(full.getClienteNombre()).append("\n\n");
      for (ItemPresupuesto it : full.getItems()) {
        sb.append(String.format("%d x %s — $%.2f  =  $%.2f%n",
            it.getCantidad(),
            it.getProducto().getNombre(),
            it.getPrecioUnitario(),
            it.getSubtotal()));
      }
      sb.append("\nTOTAL: $").append(String.format("%.2f", full.getTotal()));

      Alert a = new Alert(Alert.AlertType.INFORMATION);
      a.setTitle("Presupuesto N° " + full.getNumero());
      a.setHeaderText(null);
      TextArea ta = new TextArea(sb.toString());
      ta.setEditable(false);
      ta.setPrefRowCount(12);
      ta.setPrefColumnCount(50);
      a.getDialogPane().setContent(ta);
      a.showAndWait();
    } catch (Exception e) {
      LOG.error("Error al ver presupuesto id={}", sel.getId(), e);
    }
  }

  @FXML
  private void exportarPDF() {
    Presupuesto sel = tabla.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("exportarPDF() invocado sin selección");
      return;
    }
    LOG.info("Exportando presupuesto N° {} a PDF", sel.getNumero());
    try {
      Presupuesto full = dao.buscarPorId(sel.getId());

      FileChooser fc = new FileChooser();
      fc.setTitle("Guardar presupuesto como PDF");
      fc.getExtensionFilters().add(
          new FileChooser.ExtensionFilter("PDF", "*.pdf"));
      fc.setInitialFileName("Presupuesto_" + full.getNumero() + ".pdf");
      File destino = fc.showSaveDialog(tabla.getScene().getWindow());
      if (destino == null) {
        LOG.info("Exportación a PDF cancelada por el usuario");
        return;
      }

      LOG.debug("Generando PDF en: {}", destino.getAbsolutePath());
      PresupuestoPDF.generar(full, destino);
      LOG.info("PDF generado correctamente: {}", destino.getName());
      AbrirArchivo.abrir(destino);
    } catch (Exception e) {
      LOG.error("Error al exportar presupuesto N° {} a PDF", sel.getNumero(), e);
    }
  }

  @FXML
  private void eliminar() {
    Presupuesto sel = tabla.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("eliminar() invocado sin selección");
      return;
    }
    LOG.info("Solicitud de eliminación de presupuesto N° {}", sel.getNumero());
    Alert a = new Alert(Alert.AlertType.CONFIRMATION);
    a.setTitle("Eliminar presupuesto");
    a.setHeaderText(null);
    a.setContentText("¿Eliminar el presupuesto N° " + sel.getNumero() +
        "?\nEsta acción no se puede deshacer.");
    if (a.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
      LOG.info("Eliminación cancelada por el usuario");
      return;
    }
    try {
      LOG.debug("Ejecutando DELETE presupuesto id={}", sel.getId());
      try (var cn = com.cerrajeria.dao.ConexionDB.getConexion();
          var ps = cn.prepareStatement("DELETE FROM presupuesto WHERE id = ?")) {
        ps.setInt(1, sel.getId());
        ps.executeUpdate();
      }
      LOG.info("Presupuesto N° {} eliminado correctamente", sel.getNumero());
      cargar();
    } catch (Exception e) {
      LOG.error("Error al eliminar presupuesto id={}", sel.getId(), e);
    }
  }

  @FXML
  public void refrescar() {
    LOG.info("Refrescando historial");
    cargar();
  }
}
