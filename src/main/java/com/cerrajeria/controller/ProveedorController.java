package com.cerrajeria.controller;

import com.cerrajeria.dao.ProveedorDAO;
import com.cerrajeria.model.Proveedor;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ProveedorController {

  private static final Logger LOG = LoggerFactory.getLogger(ProveedorController.class);

  @FXML private TableView<Proveedor> tabla;
  @FXML private TableColumn<Proveedor, String> colNombre;
  @FXML private TableColumn<Proveedor, Number> colIva;
  @FXML private TableColumn<Proveedor, Number> colMarkup;
  @FXML private Button btnEditar, btnEliminar;

  private final ProveedorDAO dao = new ProveedorDAO();
  private ObservableList<Proveedor> lista;

  @FXML
  public void initialize() {
    LOG.info("Inicializando ProveedorController");
    colNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
    colIva.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getIvaPorcentaje()));
    colMarkup.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getMarkupPorcentaje()));

    tabla.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
      btnEditar.setDisable(b == null);
      btnEliminar.setDisable(b == null);
    });
    btnEditar.setDisable(true);
    btnEliminar.setDisable(true);

    cargarDatos();
  }

  private void cargarDatos() {
    try {
      LOG.info("Cargando proveedores...");
      lista = FXCollections.observableArrayList(dao.listar());
      tabla.setItems(lista);
      LOG.info("Proveedores cargados: {}", lista.size());
    } catch (Exception e) {
      LOG.error("Error al cargar proveedores", e);
    }
  }

  @FXML
  private void nuevo() {
    LOG.info("Usuario creó nuevo proveedor");
    mostrarDialogo(null);
  }

  @FXML
  private void editar() {
    Proveedor sel = tabla.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("editar() invocado sin selección");
      return;
    }
    LOG.info("Usuario editó proveedor '{}' (id={})", sel.getNombre(), sel.getId());
    mostrarDialogo(sel);
  }

  @FXML
  private void eliminar() {
    Proveedor sel = tabla.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("eliminar() invocado sin selección");
      return;
    }
    LOG.info("Solicitud de eliminación de proveedor '{}' (id={})",
            sel.getNombre(), sel.getId());

    Alert a = new Alert(Alert.AlertType.CONFIRMATION);
    a.setTitle("Eliminar Proveedor");
    a.setContentText("¿Seguro que querés eliminar a " + sel.getNombre() + "?");
    if (a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
      try {
        dao.eliminar(sel.getId());
        LOG.info("Proveedor '{}' eliminado correctamente", sel.getNombre());
        cargarDatos();
      } catch (Exception e) {
        LOG.error("Error al eliminar proveedor id={}", sel.getId(), e);
        Alert err = new Alert(Alert.AlertType.ERROR,
            "No se pudo eliminar (quizás tiene productos asociados).");
        err.show();
      }
    } else {
      LOG.info("Eliminación de proveedor cancelada");
    }
  }

  private void mostrarDialogo(Proveedor p) {
    LOG.debug("Abriendo diálogo de proveedor (modo={})",
            p == null ? "nuevo" : "edición");
    Dialog<Proveedor> dlg = new Dialog<>();
    dlg.setTitle(p == null ? "Nuevo Proveedor" : "Editar Proveedor");

    TextField txtNombre = new TextField(p == null ? "" : p.getNombre());
    TextField txtIva = new TextField(p == null ? "21" : String.valueOf(p.getIvaPorcentaje()));
    TextField txtMarkup = new TextField(p == null ? "50" : String.valueOf(p.getMarkupPorcentaje()));

    GridPane grid = new GridPane();
    grid.setHgap(10);
    grid.setVgap(10);
    grid.setPadding(new Insets(20));
    grid.add(new Label("Nombre:"), 0, 0);
    grid.add(txtNombre, 1, 0);
    grid.add(new Label("IVA %:"), 0, 1);
    grid.add(txtIva, 1, 1);
    grid.add(new Label("Ganancia %:"), 0, 2);
    grid.add(txtMarkup, 1, 2);

    dlg.getDialogPane().setContent(grid);
    dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

    dlg.setResultConverter(bt -> {
      if (bt == ButtonType.OK) {
        try {
          Proveedor nuevo = p == null ? new Proveedor() : p;
          nuevo.setNombre(txtNombre.getText().trim());
          nuevo.setIvaPorcentaje(Double.parseDouble(txtIva.getText().replace(",", ".")));
          nuevo.setMarkupPorcentaje(Double.parseDouble(txtMarkup.getText().replace(",", ".")));
          dao.guardar(nuevo);
          LOG.info("Proveedor guardado: '{}' (id={})", nuevo.getNombre(), nuevo.getId());
          return nuevo;
        } catch (Exception e) {
          LOG.error("Error al guardar proveedor desde diálogo", e);
        }
      } else {
        LOG.info("Diálogo de proveedor cancelado");
      }
      return null;
    });

    if (dlg.showAndWait().isPresent()) {
      cargarDatos();
    }
  }
}
