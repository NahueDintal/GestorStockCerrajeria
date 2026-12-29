package com.cerrajeria.dao;

import com.cerrajeria.model.ItemPresupuesto;
import com.cerrajeria.model.Presupuesto;
import com.cerrajeria.model.Producto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class PresupuestoDAO {

  private static final Logger LOG = LoggerFactory.getLogger(PresupuestoDAO.class);

  public int numeroSiguiente() throws SQLException {
    String sql = "SELECT COALESCE(MAX(numero), 0) + 1 AS n FROM presupuesto";
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      if (rs.next()) {
        int n = rs.getInt("n");
        LOG.debug("Siguiente número de presupuesto: {}", n);
        return n;
      }
    } catch (SQLException e) {
      LOG.error("Error al calcular el siguiente número de presupuesto", e);
      throw e;
    }
    LOG.warn("numeroSiguiente() no obtuvo resultado, usando 1 por defecto");
    return 1;
  }

  public int guardar(Presupuesto p) throws SQLException {
    LOG.info("Guardando presupuesto N° {} (cliente='{}', items={}, total=${})",
        p.getNumero(), p.getClienteNombre(),
        p.getItems() == null ? 0 : p.getItems().size(),
        String.format("%.2f", p.getTotal()));
    try (Connection cn = ConexionDB.getConexion()) {
      cn.setAutoCommit(false);
      LOG.debug("Transacción iniciada para presupuesto N° {}", p.getNumero());
      try {
        // 1) Insertar cabecera
        String sqlP = """
                INSERT INTO presupuesto
                (numero, fecha, validez_hasta, cliente_nombre, cliente_telefono,
                 descuento_global, observaciones, total)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        int presupuestoId;
        try (PreparedStatement ps = cn.prepareStatement(sqlP, Statement.RETURN_GENERATED_KEYS)) {
          ps.setInt(1, p.getNumero());
          ps.setDate(2, Date.valueOf(p.getFecha()));
          ps.setDate(3, p.getValidezHasta() == null ? null
              : Date.valueOf(p.getValidezHasta()));
          ps.setString(4, p.getClienteNombre());
          ps.setString(5, p.getClienteTelefono());
          ps.setDouble(6, p.getDescuentoGlobal());
          ps.setString(7, p.getObservaciones());
          ps.setDouble(8, p.getTotal());
          ps.executeUpdate();

          try (ResultSet rs = ps.getGeneratedKeys()) {
            rs.next();
            presupuestoId = rs.getInt(1);
          }
        }
        LOG.debug("Cabecera insertada: presupuestoId={}", presupuestoId);

        // 2) Insertar items
        String sqlI = """
                INSERT INTO presupuesto_item
                (presupuesto_id, producto_id, cantidad, precio_unitario, descuento_item)
                VALUES (?, ?, ?, ?, ?)
            """;
        int itemsInsertados = 0;
        try (PreparedStatement ps = cn.prepareStatement(sqlI)) {
          for (ItemPresupuesto it : p.getItems()) {
            ps.setInt(1, presupuestoId);
            ps.setInt(2, it.getProducto().getId());
            ps.setInt(3, it.getCantidad());
            ps.setDouble(4, it.getPrecioUnitario());
            ps.setDouble(5, it.getDescuentoItem());
            ps.addBatch();
            itemsInsertados++;
          }
          ps.executeBatch();
        }
        LOG.debug("Items insertados en batch: {}", itemsInsertados);

        cn.commit();
        LOG.info("Presupuesto N° {} guardado OK (id={}, {} items)",
            p.getNumero(), presupuestoId, itemsInsertados);

        p.setId(presupuestoId);
        return presupuestoId;

      } catch (SQLException e) {
        LOG.error("Error guardando presupuesto N° {} -> ROLLBACK", p.getNumero(), e);
        try {
          cn.rollback();
          LOG.debug("Rollback ejecutado para presupuesto N° {}", p.getNumero());
        } catch (SQLException re) {
          LOG.error("Fallo el rollback del presupuesto N° {}", p.getNumero(), re);
        }
        throw e;
      }
    }
  }

  public List<Presupuesto> listar() throws SQLException {
    LOG.debug("Listando presupuestos");
    String sql = "SELECT * FROM presupuesto ORDER BY fecha DESC, numero DESC";
    List<Presupuesto> lista = new ArrayList<>();
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next())
        lista.add(mapear(rs));
    } catch (SQLException e) {
      LOG.error("Error al listar presupuestos", e);
      throw e;
    }
    LOG.info("Presupuestos listados: {}", lista.size());
    return lista;
  }

  public Presupuesto buscarPorId(int id) throws SQLException {
    LOG.debug("Buscando presupuesto id={}", id);
    try (Connection cn = ConexionDB.getConexion()) {

      // 1) Cabecera
      Presupuesto p = null;
      String sql = "SELECT * FROM presupuesto WHERE id = ?";
      try (PreparedStatement ps = cn.prepareStatement(sql)) {
        ps.setInt(1, id);
        try (ResultSet rs = ps.executeQuery()) {
          if (rs.next())
            p = mapear(rs);
        }
      }
      if (p == null) {
        LOG.warn("Presupuesto id={} no encontrado", id);
        return null;
      }

      // 2) Items
      String sqlI = """
              SELECT i.*, p.nombre, p.marca, p.precio_venta
              FROM presupuesto_item i
              LEFT JOIN producto p ON p.id = i.producto_id
              WHERE i.presupuesto_id = ?
          """;
      List<ItemPresupuesto> items = new ArrayList<>();
      try (PreparedStatement ps = cn.prepareStatement(sqlI)) {
        ps.setInt(1, id);
        try (ResultSet rs = ps.executeQuery()) {
          while (rs.next()) {
            Producto prod = new Producto();
            prod.setId(rs.getInt("producto_id"));
            prod.setNombre(rs.getString("nombre"));
            prod.setMarca(rs.getString("marca"));
            prod.setPrecioVenta(rs.getDouble("precio_venta"));

            ItemPresupuesto it = new ItemPresupuesto(
                prod,
                rs.getInt("cantidad"),
                rs.getDouble("precio_unitario"),
                rs.getDouble("descuento_item"));
            it.setId(rs.getInt("id"));
            items.add(it);
          }
        }
      }
      p.setItems(items);
      LOG.debug("Presupuesto id={} cargado: N° {}, {} items",
          id, p.getNumero(), items.size());
      return p;

    } catch (SQLException e) {
      LOG.error("Error al buscar presupuesto id={}", id, e);
      throw e;
    }
  }

  public List<Presupuesto> buscar(String texto) throws SQLException {
    LOG.debug("Buscando presupuestos por texto: '{}'", texto);
    String sql = """
            SELECT * FROM presupuesto
            WHERE LOWER(cliente_nombre) LIKE ?
               OR CAST(numero AS CHAR) LIKE ?
            ORDER BY fecha DESC, numero DESC
        """;
    String like = "%" + (texto == null ? "" : texto.toLowerCase()) + "%";
    List<Presupuesto> lista = new ArrayList<>();
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql)) {
      ps.setString(1, like);
      ps.setString(2, like);
      try (ResultSet rs = ps.executeQuery()) {
        while (rs.next())
          lista.add(mapear(rs));
      }
    } catch (SQLException e) {
      LOG.error("Error al buscar presupuestos con texto '{}'", texto, e);
      throw e;
    }
    LOG.info("Búsqueda de presupuestos '{}' -> {} resultados", texto, lista.size());
    return lista;
  }

  private Presupuesto mapear(ResultSet rs) throws SQLException {
    Presupuesto p = new Presupuesto();
    p.setId(rs.getInt("id"));
    p.setNumero(rs.getInt("numero"));
    p.setFecha(rs.getDate("fecha").toLocalDate());
    Date v = rs.getDate("validez_hasta");
    p.setValidezHasta(v == null ? null : v.toLocalDate());
    p.setClienteNombre(rs.getString("cliente_nombre"));
    p.setClienteTelefono(rs.getString("cliente_telefono"));
    p.setDescuentoGlobal(rs.getDouble("descuento_global"));
    p.setObservaciones(rs.getString("observaciones"));
    return p;
  }
}
