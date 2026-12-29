package com.cerrajeria.controller;

import com.cerrajeria.dao.ProveedorDAO;
import com.cerrajeria.model.Proveedor;
import com.cerrajeria.util.ImportadorProductos;
import com.cerrajeria.util.ImportadorX28;
import com.cerrajeria.util.ImportadorXlsx;
import com.cerrajeria.util.PdfToCsvConverter;
import com.cerrajeria.util.Tema;
import com.cerrajeria.util.ToggleSwitch;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;

public class MainController {

  private static final Logger LOG = LoggerFactory.getLogger(MainController.class);

  @FXML private MenuBar menuBar;
  @FXML private ToggleSwitch themeSwitch;
  @FXML private TabPane tabPane;
  @FXML private HistorialController historialViewController;
  @FXML private ProductoController productoViewController;
  @FXML private ProveedorController proveedorViewController;

  @FXML
  public void initialize() {
    LOG.info("Inicializando MainController");
    boolean esOscuro = (Tema.getActual() == Tema.Modo.OSCURO);
    themeSwitch.setSelectedSilent(esOscuro);
    themeSwitch.setOnToggle(() -> {
      LOG.info("Usuario cambió el tema");
      Tema.alternar(menuBar.getScene());
    });

    tabPane.getSelectionModel().selectedItemProperty().addListener((obs, vieja, nueva) -> {
      if (nueva != null) {
        LOG.debug("Pestaña activa: {}", nueva.getText());
        if ("Historial".equals(nueva.getText()) && historialViewController != null) {
          LOG.info("Refrescando historial al cambiar de pestaña");
          historialViewController.refrescar();
        }
      }
    });
  }

  @FXML
  private void temaClaro() {
    LOG.info("Usuario aplicó tema CLARO");
    Tema.aplicar(menuBar.getScene(), Tema.Modo.CLARO);
    themeSwitch.setSelectedSilent(false);
  }

  @FXML
  private void temaOscuro() {
    LOG.info("Usuario aplicó tema OSCURO");
    Tema.aplicar(menuBar.getScene(), Tema.Modo.OSCURO);
    themeSwitch.setSelectedSilent(true);
  }

  @FXML
  private void salir() {
    LOG.info("Usuario solicitó salir de la aplicación");
    Platform.exit();
  }

  @FXML
  private void acercaDe() {
    LOG.info("Usuario abrió 'Acerca de'");
    Alert a = new Alert(Alert.AlertType.INFORMATION);
    a.setTitle("Acerca de");
    a.setHeaderText("Cerrajería — Lista de Precios");
    a.setContentText("Versión 1.0.0\n\nGestión de productos y presupuestos.");
    a.showAndWait();
  }

  /** ÚNICO método de importación: detecta solo si es Excel, PDF, X28 o CSV */
  @FXML
  private void importar() {
    LOG.info("Usuario inició flujo de importación");
    FileChooser fc = new FileChooser();
    fc.setTitle("Seleccionar lista de precios");
    fc.getExtensionFilters().addAll(
        new FileChooser.ExtensionFilter("Listas (*.xlsx, *.xls, *.pdf, *.txt, *.csv)", "*.xlsx", "*.xls", "*.pdf",
            "*.txt", "*.csv"),
        new FileChooser.ExtensionFilter("Todos los archivos", "*.*"));

    File archivo = fc.showOpenDialog(menuBar.getScene().getWindow());
    if (archivo == null) {
      LOG.info("Importación cancelada por el usuario (sin archivo seleccionado)");
      return;
    }
    LOG.info("Archivo seleccionado para importar: {} ({} bytes)",
            archivo.getName(), archivo.length());

    File csvTemporal = null;

    try {
      List<Proveedor> proveedores = new ProveedorDAO().listar();
      LOG.debug("Proveedores disponibles: {}", proveedores.size());
      Proveedor proveedor = dialogoProveedor(proveedores);
      if (proveedor == null) {
        LOG.info("Importación cancelada (sin proveedor seleccionado)");
        return;
      }
      LOG.info("Proveedor confirmado para importación: {} (id={})",
              proveedor.getNombre(), proveedor.getId());

      ImportadorProductos.Resultado r;
      String nombreArchivo = archivo.getName().toLowerCase();

      if (nombreArchivo.endsWith(".xlsx") || nombreArchivo.endsWith(".xls")) {
        LOG.info("Rama EXCEL (.xlsx/.xls) para: {}", archivo.getName());
        r = ImportadorXlsx.importar(archivo, proveedor);
      } else if (nombreArchivo.endsWith(".pdf")) {
        LOG.info("Rama PDF: convirtiendo a CSV temporal: {}", archivo.getName());
        csvTemporal = PdfToCsvConverter.convertir(archivo);
        LOG.debug("CSV temporal generado en: {}", csvTemporal.getAbsolutePath());
        LOG.info("Rama PDF: importando datos del CSV temporal");
        r = ImportadorProductos.importar(csvTemporal, proveedor);
      } else if (nombreArchivo.endsWith(".txt") || nombreArchivo.contains("x28") || nombreArchivo.contains("x-28")) {
        LOG.info("Rama X-28 (.txt): {}", archivo.getName());
        r = ImportadorX28.importar(archivo, proveedor);
      } else {
        LOG.info("Rama CSV genérico: {}", archivo.getName());
        r = ImportadorProductos.importar(archivo, proveedor);
      }

      LOG.info("Importación finalizada: {}", r);
      Alert ok = new Alert(Alert.AlertType.INFORMATION);
      ok.setTitle("Importación terminada");
      ok.setHeaderText("Proveedor: " + proveedor.getNombre());
      ok.setContentText(r.toString());
      ok.showAndWait();

      if (productoViewController != null) {
        LOG.debug("Refrescando ProductoController tras importación");
        productoViewController.refrescar();
      }
    } catch (Exception e) {
      LOG.error("Error durante la importación del archivo '{}'", archivo.getName(), e);
      Alert err = new Alert(Alert.AlertType.ERROR);
      err.setTitle("Error al importar");
      err.setHeaderText("No se pudo leer el archivo");
      err.setContentText(e.getMessage() == null ? e.toString() : e.getMessage());
      err.showAndWait();
    } finally {
      if (csvTemporal != null && csvTemporal.exists()) {
        boolean deleted = csvTemporal.delete();
        LOG.debug("Limpieza CSV temporal '{}': {}", csvTemporal.getName(),
                deleted ? "eliminado" : "NO se pudo eliminar");
      }
    }
  }

  private Proveedor dialogoProveedor(List<Proveedor> existentes) {
    LOG.debug("Abriendo diálogo de proveedor ({} existentes)", existentes.size());
    Dialog<Proveedor> dlg = new Dialog<>();
    dlg.setTitle("Datos del proveedor");
    dlg.setHeaderText("¿De qué proveedor es esta lista?");

    ComboBox<Proveedor> cbProv = new ComboBox<>(FXCollections.observableArrayList(existentes));
    cbProv.setPromptText("Elegí uno o creá uno nuevo");
    TextField txtNombre = new TextField();
    txtNombre.setPromptText("Nombre del proveedor");
    TextField txtIva = new TextField("21");
    TextField txtMarkup = new TextField("50");
    Label lblPreview = new Label();

    Runnable actualizar = () -> {
      try {
        double iva = Double.parseDouble(txtIva.getText().replace(",", "."));
        double mk = Double.parseDouble(txtMarkup.getText().replace(",", "."));
        double factor = (1 + iva / 100.0) * (1 + mk / 100.0);
        lblPreview.setText(String.format(
            "Precio final = costo × %.3f  (ganancia del %.1f%% sobre costo)",
            factor, (factor - 1) * 100));
      } catch (Exception e) {
        lblPreview.setText("Revisá los porcentajes");
      }
    };
    txtIva.textProperty().addListener((o, a, b) -> actualizar.run());
    txtMarkup.textProperty().addListener((o, a, b) -> actualizar.run());

    cbProv.valueProperty().addListener((o, a, b) -> {
      if (b != null) {
        LOG.debug("Proveedor seleccionado en diálogo: {}", b.getNombre());
        txtNombre.setText(b.getNombre());
        txtIva.setText(String.valueOf(b.getIvaPorcentaje()));
        txtMarkup.setText(String.valueOf(b.getMarkupPorcentaje()));
      }
    });

    GridPane grid = new GridPane();
    grid.setHgap(10);
    grid.setVgap(10);
    grid.setPadding(new Insets(20));
    grid.add(new Label("Proveedor:"), 0, 0);
    grid.add(cbProv, 1, 0);
    grid.add(new Label("Nombre:"), 0, 1);
    grid.add(txtNombre, 1, 1);
    grid.add(new Label("IVA %:"), 0, 2);
    grid.add(txtIva, 1, 2);
    grid.add(new Label("Ganancia %:"), 0, 3);
    grid.add(txtMarkup, 1, 3);
    grid.add(lblPreview, 0, 4, 2, 1);

    dlg.getDialogPane().setContent(grid);
    dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

    Node okBtn = dlg.getDialogPane().lookupButton(ButtonType.OK);
    okBtn.setDisable(true);
    txtNombre.textProperty().addListener((o, a, b) -> okBtn.setDisable(b == null || b.isBlank()));

    dlg.setResultConverter(bt -> {
      if (bt != ButtonType.OK) {
        LOG.info("Diálogo de proveedor cancelado");
        return null;
      }
      try {
        Proveedor p = cbProv.getValue();
        if (p == null) p = new Proveedor();
        p.setNombre(txtNombre.getText().trim());
        p.setIvaPorcentaje(Double.parseDouble(txtIva.getText().replace(",", ".")));
        p.setMarkupPorcentaje(Double.parseDouble(txtMarkup.getText().replace(",", ".")));
        new ProveedorDAO().guardar(p);
        LOG.info("Proveedor guardado desde diálogo: {} (id={})", p.getNombre(), p.getId());
        return p;
      } catch (Exception e) {
        LOG.error("Error al guardar proveedor desde diálogo", e);
        return null;
      }
    });

    actualizar.run();
    return dlg.showAndWait().orElse(null);
  }
}
