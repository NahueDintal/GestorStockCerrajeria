package com.cerrajeria.controller;

import com.cerrajeria.dao.CategoriaDAO;
import com.cerrajeria.dao.ProductoDAO;
import com.cerrajeria.model.Categoria;
import com.cerrajeria.model.Producto;
import com.cerrajeria.util.TableUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ProductoController {

  private static final Logger LOG = LoggerFactory.getLogger(ProductoController.class);

  @FXML private TextField txtBuscar;
  @FXML private ComboBox<Categoria> cbFiltroCategoria;
  @FXML private Button btnNuevo, btnEditar, btnEliminar, btnRefrescar;
  @FXML private TableView<Producto> tabla;
  @FXML private TableColumn<Producto, String> colNombre, colMarca, colCategoria;
  @FXML private TableColumn<Producto, Double> colPrecio;
  @FXML private TableColumn<Producto, Integer> colStock;
  @FXML private Button btnImportar;

  private final ProductoDAO dao = new ProductoDAO();
  private ObservableList<Producto> todos;
  private FilteredList<Producto> filtrados;

  @FXML
  public void initialize() {
    LOG.info("Inicializando ProductoController");
    configurarColumnas();
    configurarFiltros();
    cargarDatos();
    configurarDobleClic();
    actualizarBotones();
  }

  private void configurarColumnas() {
    colNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
    colMarca.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMarca()));
    colCategoria.setCellValueFactory(c -> new SimpleStringProperty(
        c.getValue().getCategoria() == null ? "" : c.getValue().getCategoria().getNombre()));
    colPrecio.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getPrecioVenta()));
    colStock.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getStock()));

    colPrecio.setCellFactory(col -> new TableCell<>() {
      @Override protected void updateItem(Double v, boolean empty) {
        super.updateItem(v, empty);
        setText(empty || v == null ? null : String.format("$%.2f", v));
      }
    });

    colStock.setCellFactory(col -> new TableCell<>() {
      @Override protected void updateItem(Integer v, boolean empty) {
        super.updateItem(v, empty);
        if (empty || v == null) {
          setText(null);
          setStyle("");
          return;
        }
        setText(String.valueOf(v));
        Producto p = getTableRow() == null ? null : getTableRow().getItem();
        setStyle(p != null && p.necesitaReposicion()
            ? "-fx-text-fill: red; -fx-font-weight: bold;"
            : "");
      }
    });
  }

  private void configurarFiltros() {
    try {
      var lista = FXCollections.observableArrayList(new CategoriaDAO().listar());
      lista.add(0, new Categoria(-1, "— Todas —"));
      cbFiltroCategoria.setItems(lista);
      cbFiltroCategoria.getSelectionModel().selectFirst();
      LOG.debug("Categorías cargadas para filtro: {}", lista.size());
    } catch (Exception e) {
      LOG.error("Error al cargar categorías para filtro", e);
    }

    txtBuscar.textProperty().addListener((o, a, b) -> {
      LOG.debug("Filtro texto productos: '{}'", b);
      aplicarFiltros();
    });
    cbFiltroCategoria.valueProperty().addListener((o, a, b) -> {
      LOG.debug("Filtro categoría productos: {}",
              b == null ? "null" : b.getNombre());
      aplicarFiltros();
    });
  }

  private void cargarDatos() {
    try {
      LOG.info("Cargando productos activos...");
      todos = FXCollections.observableArrayList(dao.listarActivos());
      filtrados = new FilteredList<>(todos, p -> true);
      SortedList<Producto> ordenados = new SortedList<>(filtrados);
      ordenados.comparatorProperty().bind(tabla.comparatorProperty());
      tabla.setItems(ordenados);
      LOG.info("Productos cargados: {}", todos.size());

      Platform.runLater(() -> {
        LOG.debug("Auto-ajustando columnas de la tabla de productos");
        TableUtils.autoAjustarColumnas(tabla, 400);
      });
    } catch (Exception e) {
      LOG.error("Error al cargar productos", e);
    }
  }

  private void aplicarFiltros() {
    if (filtrados == null) return;
    String q = txtBuscar.getText() == null ? "" : txtBuscar.getText().toLowerCase();
    Categoria cat = cbFiltroCategoria.getValue();
    boolean filtrarPorCat = (cat != null && cat.getId() != -1);
    filtrados.setPredicate(p -> {
      boolean okCat = !filtrarPorCat
          || (p.getCategoria() != null && p.getCategoria().getId() == cat.getId());
      boolean okTxt = q.isEmpty()
          || (p.getNombre() != null && p.getNombre().toLowerCase().contains(q))
          || (p.getMarca() != null && p.getMarca().toLowerCase().contains(q))
          || (p.getModelo() != null && p.getModelo().toLowerCase().contains(q));
      return okCat && okTxt;
    });
    LOG.debug("Filtros aplicados: {} productos visibles", filtrados.size());
  }

  private void configurarDobleClic() {
    tabla.setRowFactory(tv -> {
      TableRow<Producto> row = new TableRow<>();
      row.setOnMouseClicked(ev -> {
        if (ev.getClickCount() == 2 && !row.isEmpty()) {
          LOG.debug("Doble clic en producto '{}' -> editar",
                  row.getItem().getNombre());
          editar();
        }
      });
      return row;
    });
  }

  private void actualizarBotones() {
    tabla.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
      btnEditar.setDisable(b == null);
      btnEliminar.setDisable(b == null);
    });
    btnEditar.setDisable(true);
    btnEliminar.setDisable(true);
  }

  @FXML
  private void nuevo() {
    LOG.info("Usuario creó nuevo producto");
    abrirFormulario(null);
  }

  @FXML
  private void editar() {
    Producto sel = tabla.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("editar() invocado sin selección");
      return;
    }
    LOG.info("Usuario editó producto '{}' (id={})", sel.getNombre(), sel.getId());
    abrirFormulario(sel);
  }

  private void abrirFormulario(Producto p) {
    try {
      LOG.debug("Abriendo formulario de producto (modo={})",
              p == null ? "nuevo" : "edición");
      FXMLLoader loader = new FXMLLoader(
          getClass().getResource("/views/ProductoFormView.fxml"));
      Parent root = loader.load();

      ProductoFormController ctrl = loader.getController();
      ctrl.setProducto(p);

      Stage dialog = new Stage();
      dialog.initModality(Modality.APPLICATION_MODAL);
      dialog.setTitle(p == null ? "Nuevo producto" : "Editar producto");
      dialog.setScene(new Scene(root, 720, 620));
      dialog.setResizable(false);
      dialog.showAndWait();

      if (ctrl.isGuardado()) {
        LOG.info("Formulario cerrado con cambios guardados, recargando...");
        cargarDatos();
        aplicarFiltros();
      } else {
        LOG.debug("Formulario cerrado sin cambios");
      }
    } catch (Exception e) {
      LOG.error("Error al abrir formulario de producto", e);
    }
  }

  @FXML
  private void eliminar() {
    Producto sel = tabla.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("eliminar() invocado sin selección");
      return;
    }
    LOG.info("Solicitud de desactivación de producto '{}' (id={})",
            sel.getNombre(), sel.getId());

    Alert a = new Alert(Alert.AlertType.CONFIRMATION);
    a.setTitle("Eliminar producto");
    a.setHeaderText(null);
    a.setContentText("¿Desactivar \"" + sel.getNombre() + "\"?");
    if (a.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
      LOG.info("Desactivación cancelada por el usuario");
      return;
    }

    try {
      dao.desactivar(sel.getId());
      LOG.info("Producto '{}' (id={}) desactivado", sel.getNombre(), sel.getId());
      cargarDatos();
      aplicarFiltros();
    } catch (Exception e) {
      LOG.error("Error al desactivar producto id={}", sel.getId(), e);
    }
  }

  @FXML
  public void refrescar() {
    LOG.info("Refrescando lista de productos");
    cargarDatos();
    aplicarFiltros();
  }

  @FXML
  private void importar() {
    LOG.info("Usuario solicitó importar productos desde Excel");
    try {
      if (new com.cerrajeria.dao.ProveedorDAO().listar().isEmpty()) {
        LOG.warn("No hay proveedores cargados; importación bloqueada");
        new Alert(Alert.AlertType.WARNING,
            "Primero cargá un proveedor (menú Proveedores).").showAndWait();
        return;
      }
      javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
      fc.setTitle("Seleccionar lista de precios");
      fc.getExtensionFilters().add(
          new javafx.stage.FileChooser.ExtensionFilter("Excel", "*.xlsx", "*.xls"));
      java.io.File archivo = fc.showOpenDialog(tabla.getScene().getWindow());
      if (archivo == null) {
        LOG.info("Selección de archivo cancelada");
        return;
      }
      LOG.info("Archivo Excel seleccionado: {}", archivo.getName());

      DialogoImportarXlsx dlg = new DialogoImportarXlsx(archivo);
      var res = dlg.showAndWait();
      res.ifPresentOrElse(r -> {
        LOG.info("Importación desde ProductoController completada: {}", r);
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setHeaderText("Importación terminada");
        a.setContentText(r.toString());
        a.showAndWait();
        cargarDatos();
        aplicarFiltros();
      }, () -> LOG.info("Importación cancelada o sin resultado"));
    } catch (Exception e) {
      LOG.error("Error en flujo de importación desde ProductoController", e);
      new Alert(Alert.AlertType.ERROR,
          "Error: " + (e.getMessage() == null ? e.toString() : e.getMessage()))
          .showAndWait();
    }
  }
}
