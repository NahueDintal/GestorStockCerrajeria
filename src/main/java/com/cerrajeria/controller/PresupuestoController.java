package com.cerrajeria.controller;

import com.cerrajeria.dao.CategoriaDAO;
import com.cerrajeria.dao.ProductoDAO;
import com.cerrajeria.dao.PresupuestoDAO;
import com.cerrajeria.model.*;
import com.cerrajeria.util.AbrirArchivo;
import com.cerrajeria.util.PresupuestoPDF;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.stage.FileChooser;
import javafx.util.converter.IntegerStringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;

public class PresupuestoController {

  private static final Logger LOG = LoggerFactory.getLogger(PresupuestoController.class);

  @FXML private TextField txtBuscarProducto;
  @FXML private ComboBox<Categoria> cbFiltroCategoria;
  @FXML private TableView<Producto> tablaProductos;
  @FXML private TableColumn<Producto, String> colProdNombre, colProdMarca;
  @FXML private TableColumn<Producto, Double> colProdPrecio;

  @FXML private TableView<ItemPresupuesto> tablaCarrito;
  @FXML private TableColumn<ItemPresupuesto, String> colItemProducto;
  @FXML private TableColumn<ItemPresupuesto, Integer> colItemCantidad;
  @FXML private TableColumn<ItemPresupuesto, Double> colItemPrecio;
  @FXML private TableColumn<ItemPresupuesto, Double> colItemSubtotal;
  @FXML private TableColumn<ItemPresupuesto, Void> colItemQuitar;

  @FXML private TextField txtClienteNombre, txtClienteTelefono;
  @FXML private TextField txtDescuentoGlobal;
  @FXML private TextArea txtObservaciones;
  @FXML private Label lblNumero, lblSubtotal, lblTotal;

  private final ProductoDAO prodDAO = new ProductoDAO();
  private final PresupuestoDAO presDAO = new PresupuestoDAO();

  private ObservableList<Producto> todosProductos;
  private FilteredList<Producto> productosFiltrados;
  private final ObservableList<ItemPresupuesto> carrito = FXCollections.observableArrayList();

  @FXML
  public void initialize() {
    LOG.info("Inicializando PresupuestoController");
    configurarTablaProductos();
    configurarTablaCarrito();
    configurarFiltros();
    configurarDobleClicProductos();
    cargarProductos();
    cargarNumeroSiguiente();

    carrito.addListener((ListChangeListener<ItemPresupuesto>) c -> {
      LOG.debug("Carrito modificado: {} items", carrito.size());
      recalcular();
    });
    txtDescuentoGlobal.textProperty().addListener((o, a, b) -> {
      LOG.debug("Descuento global cambiado a: '{}'", b);
      recalcular();
    });
  }

  private void configurarTablaProductos() {
    colProdNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
    colProdMarca.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMarca()));
    colProdPrecio.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getPrecioVenta()));
    colProdPrecio.setCellFactory(col -> new TableCell<>() {
      @Override protected void updateItem(Double v, boolean empty) {
        super.updateItem(v, empty);
        setText(empty || v == null ? null : String.format("$%.2f", v));
      }
    });
  }

  private void configurarFiltros() {
    try {
      var lista = FXCollections.observableArrayList(new CategoriaDAO().listar());
      lista.add(0, new Categoria(-1, "— Todas —"));
      cbFiltroCategoria.setItems(lista);
      cbFiltroCategoria.getSelectionModel().selectFirst();
      LOG.debug("Categorías cargadas en filtro: {}", lista.size());
    } catch (Exception e) {
      LOG.error("Error al cargar categorías para filtro", e);
    }

    txtBuscarProducto.textProperty().addListener((o, a, b) -> {
      LOG.debug("Filtro texto productos: '{}'", b);
      aplicarFiltros();
    });
    cbFiltroCategoria.valueProperty().addListener((o, a, b) -> {
      LOG.debug("Filtro categoría productos: {}",
              b == null ? "null" : b.getNombre());
      aplicarFiltros();
    });
  }

  private void cargarProductos() {
    try {
      LOG.info("Cargando productos activos...");
      todosProductos = FXCollections.observableArrayList(prodDAO.listarActivos());
      productosFiltrados = new FilteredList<>(todosProductos, p -> true);
      SortedList<Producto> ordenados = new SortedList<>(productosFiltrados);
      ordenados.comparatorProperty().bind(tablaProductos.comparatorProperty());
      tablaProductos.setItems(ordenados);
      LOG.info("Productos cargados: {}", todosProductos.size());
    } catch (Exception e) {
      LOG.error("Error al cargar productos", e);
    }
  }

  private void aplicarFiltros() {
    if (productosFiltrados == null) return;
    String q = txtBuscarProducto.getText() == null ? "" : txtBuscarProducto.getText().toLowerCase();
    Categoria cat = cbFiltroCategoria.getValue();
    boolean filtrarPorCat = (cat != null && cat.getId() != -1);
    productosFiltrados.setPredicate(p -> {
      boolean okCat = !filtrarPorCat
          || (p.getCategoria() != null && p.getCategoria().getId() == cat.getId());
      boolean okTxt = q.isEmpty()
          || (p.getNombre() != null && p.getNombre().toLowerCase().contains(q))
          || (p.getMarca() != null && p.getMarca().toLowerCase().contains(q))
          || (p.getModelo() != null && p.getModelo().toLowerCase().contains(q));
      return okCat && okTxt;
    });
    LOG.debug("Filtros aplicados: {} productos visibles", productosFiltrados.size());
  }

  private void configurarDobleClicProductos() {
    tablaProductos.setRowFactory(tv -> {
      TableRow<Producto> row = new TableRow<>();
      row.setOnMouseClicked(ev -> {
        if (ev.getClickCount() == 2 && !row.isEmpty()) {
          LOG.debug("Doble clic en producto '{}' -> agregar al carrito",
                  row.getItem().getNombre());
          agregarAlCarrito(row.getItem());
        }
      });
      return row;
    });
  }

  @FXML
  private void agregarSeleccionado() {
    Producto sel = tablaProductos.getSelectionModel().getSelectedItem();
    if (sel == null) {
      LOG.debug("agregarSeleccionado() sin producto seleccionado");
      return;
    }
    LOG.info("Usuario agregó producto al carrito: {}", sel.getNombre());
    agregarAlCarrito(sel);
  }

  private void agregarAlCarrito(Producto p) {
    carrito.stream()
        .filter(i -> i.getProducto().getId() == p.getId())
        .findFirst()
        .ifPresentOrElse(
            i -> {
              i.setCantidad(i.getCantidad() + 1);
              LOG.debug("Incrementada cantidad de '{}' -> {}", p.getNombre(), i.getCantidad());
            },
            () -> {
              carrito.add(new ItemPresupuesto(p, 1, p.getPrecioVenta(), 0));
              LOG.debug("Nuevo item en carrito: {} x1", p.getNombre());
            });
    tablaCarrito.refresh();
    recalcular();
  }

  private void configurarTablaCarrito() {
    colItemProducto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProducto().getNombre()));

    colItemCantidad.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getCantidad()));
    colItemCantidad.setCellFactory(TextFieldTableCell.forTableColumn(new IntegerStringConverter()));
    colItemCantidad.setOnEditCommit(ev -> {
      ItemPresupuesto it = ev.getRowValue();
      int nueva = Math.max(1, ev.getNewValue());
      LOG.debug("Cantidad editada para '{}': {} -> {}",
              it.getProducto().getNombre(), it.getCantidad(), nueva);
      it.setCantidad(nueva);
      tablaCarrito.refresh();
      recalcular();
    });

    colItemPrecio.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getPrecioUnitario()));
    colItemPrecio.setCellFactory(col -> new TableCell<>() {
      @Override protected void updateItem(Double v, boolean empty) {
        super.updateItem(v, empty);
        setText(empty || v == null ? null : String.format("$%.2f", v));
      }
    });

    colItemSubtotal.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getSubtotal()));
    colItemSubtotal.setCellFactory(col -> new TableCell<>() {
      @Override protected void updateItem(Double v, boolean empty) {
        super.updateItem(v, empty);
        setText(empty || v == null ? null : String.format("$%.2f", v));
      }
    });

    colItemQuitar.setCellFactory(col -> new TableCell<>() {
      private final Button btn = new Button("✖");
      {
        btn.setOnAction(e -> {
          ItemPresupuesto it = getTableView().getItems().get(getIndex());
          LOG.info("Usuario quitó item del carrito: {}", it.getProducto().getNombre());
          carrito.remove(it);
        });
        btn.setStyle("-fx-base: #E57373; -fx-padding: 2 8 2 8;");
      }

      @Override protected void updateItem(Void v, boolean empty) {
        super.updateItem(v, empty);
        setGraphic(empty ? null : btn);
      }
    });

    tablaCarrito.setItems(carrito);
    tablaCarrito.setEditable(true);
  }

  private void recalcular() {
    double subtotal = carrito.stream().mapToDouble(ItemPresupuesto::getSubtotal).sum();
    double desc = parseDouble(txtDescuentoGlobal.getText());
    double total = subtotal * (1 - desc / 100.0);
    lblSubtotal.setText(String.format("$%.2f", subtotal));
    lblTotal.setText(String.format("$%.2f", total));
    LOG.debug("Recalculado: subtotal={}, descuento={}%, total={}", subtotal, desc, total);
  }

  private void cargarNumeroSiguiente() {
    try {
      int n = presDAO.numeroSiguiente();
      lblNumero.setText("N° " + n);
      LOG.debug("Siguiente número de presupuesto: {}", n);
    } catch (Exception e) {
      LOG.error("No se pudo obtener el siguiente número de presupuesto", e);
      lblNumero.setText("N° ?");
    }
  }

  @FXML
  private void guardar() {
    LOG.info("Usuario solicitó guardar presupuesto");
    if (carrito.isEmpty()) {
      LOG.warn("Intento de guardar con carrito vacío");
      alerta(Alert.AlertType.WARNING, "Carrito vacío",
          "Agregá al menos un producto antes de guardar.");
      return;
    }
    try {
      Presupuesto p = new Presupuesto();
      p.setNumero(presDAO.numeroSiguiente());
      p.setClienteNombre(txtClienteNombre.getText());
      p.setClienteTelefono(txtClienteTelefono.getText());
      p.setDescuentoGlobal(parseDouble(txtDescuentoGlobal.getText()));
      p.setObservaciones(txtObservaciones.getText());
      p.setItems(new ArrayList<>(carrito));

      LOG.info("Guardando presupuesto N° {} con {} items", p.getNumero(), carrito.size());
      presDAO.guardar(p);
      LOG.info("Presupuesto N° {} guardado correctamente (total=${})",
              p.getNumero(), String.format("%.2f", p.getTotal()));

      alerta(Alert.AlertType.INFORMATION, "Presupuesto guardado",
          "Se guardó el presupuesto N° " + p.getNumero() +
              "\nTotal: " + String.format("$%.2f", p.getTotal()));

      limpiar();
    } catch (Exception e) {
      LOG.error("Error al guardar presupuesto", e);
      alerta(Alert.AlertType.ERROR, "Error al guardar",
              e.getMessage() == null ? e.toString() : e.getMessage());
    }
  }

  @FXML
  private void exportarPDF() {
    LOG.info("Usuario solicitó exportar presupuesto a PDF");
    if (carrito.isEmpty()) {
      LOG.warn("Intento de exportar PDF con carrito vacío");
      alerta(Alert.AlertType.WARNING, "Carrito vacío",
          "Agregá productos antes de exportar.");
      return;
    }

    FileChooser fc = new FileChooser();
    fc.setTitle("Guardar presupuesto como PDF");
    fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
    fc.setInitialFileName("Presupuesto_" +
        lblNumero.getText().replaceAll("[^0-9]", "") + ".pdf");

    File destino = fc.showSaveDialog(tablaCarrito.getScene().getWindow());
    if (destino == null) {
      LOG.info("Exportación a PDF cancelada por el usuario");
      return;
    }

    Presupuesto p = new Presupuesto();
    try {
      p.setNumero(Integer.parseInt(lblNumero.getText().replaceAll("[^0-9]", "")));
    } catch (NumberFormatException ex) {
      LOG.warn("No se pudo parsear el número de presupuesto, usando 0");
      p.setNumero(0);
    }
    p.setClienteNombre(txtClienteNombre.getText());
    p.setClienteTelefono(txtClienteTelefono.getText());
    p.setDescuentoGlobal(parseDouble(txtDescuentoGlobal.getText()));
    p.setObservaciones(txtObservaciones.getText());
    p.setItems(new ArrayList<>(carrito));

    try {
      LOG.debug("Generando PDF en: {}", destino.getAbsolutePath());
      PresupuestoPDF.generar(p, destino);
      LOG.info("PDF de presupuesto N° {} generado correctamente: {}",
              p.getNumero(), destino.getName());
    } catch (Exception e) {
      LOG.error("Error al generar PDF del presupuesto N° {}", p.getNumero(), e);
      alerta(Alert.AlertType.ERROR, "Error al generar PDF",
          e.getMessage() == null ? e.toString() : e.getMessage());
      return;
    }

    AbrirArchivo.abrir(destino);
    LOG.debug("PDF abierto con el visor del sistema");
  }

  @FXML
  private void limpiar() {
    LOG.info("Usuario limpió el formulario de presupuesto");
    carrito.clear();
    txtClienteNombre.clear();
    txtClienteTelefono.clear();
    txtDescuentoGlobal.clear();
    txtObservaciones.clear();
    cargarNumeroSiguiente();
    recalcular();
  }

  private double parseDouble(String s) {
    if (s == null || s.isBlank()) return 0;
    try {
      return Double.parseDouble(s.replace(",", "."));
    } catch (NumberFormatException e) {
      LOG.warn("No se pudo parsear double '{}', usando 0", s);
      return 0;
    }
  }

  private void alerta(Alert.AlertType t, String titulo, String msj) {
    Alert a = new Alert(t);
    a.setTitle(titulo);
    a.setHeaderText(null);
    a.setContentText(msj);
    a.showAndWait();
  }
}
