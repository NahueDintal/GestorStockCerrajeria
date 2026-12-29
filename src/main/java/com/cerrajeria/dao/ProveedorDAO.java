package com.cerrajeria.dao;

import com.cerrajeria.model.Proveedor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ProveedorDAO {

  private static final Logger LOG = LoggerFactory.getLogger(ProveedorDAO.class);

  public List<Proveedor> listar() throws SQLException {
    LOG.debug("Listando proveedores");
    String sql = "SELECT * FROM proveedor ORDER BY nombre";
    List<Proveedor> lista = new ArrayList<>();
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next())
        lista.add(mapear(rs));
    } catch (SQLException e) {
      LOG.error("Error al listar proveedores", e);
      throw e;
    }
    LOG.info("Proveedores listados: {}", lista.size());
    return lista;
  }

  public Proveedor buscarPorNombre(String nombre) throws SQLException {
    LOG.debug("Buscando proveedor por nombre: '{}'", nombre);
    String sql = "SELECT * FROM proveedor WHERE LOWER(nombre) = LOWER(?)";
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql)) {
      ps.setString(1, nombre);
      try (ResultSet rs = ps.executeQuery()) {
        if (rs.next()) {
          Proveedor p = mapear(rs);
          LOG.debug("Proveedor '{}' encontrado: id={}", nombre, p.getId());
          return p;
        }
      }
    } catch (SQLException e) {
      LOG.error("Error al buscar proveedor por nombre '{}'", nombre, e);
      throw e;
    }
    LOG.debug("Proveedor '{}' no encontrado", nombre);
    return null;
  }

  public int guardar(Proveedor p) throws SQLException {
    LOG.info("Guardando proveedor: '{}' (iva={}%, markup={}%, id={})",
        p.getNombre(), p.getIvaPorcentaje(), p.getMarkupPorcentaje(), p.getId());
    String sql = """
            INSERT INTO proveedor (nombre, iva_porcentaje, markup_porcentaje, observaciones)
            VALUES (?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                iva_porcentaje = VALUES(iva_porcentaje),
                markup_porcentaje = VALUES(markup_porcentaje),
                observaciones = VALUES(observaciones)
        """;
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
      ps.setString(1, p.getNombre());
      ps.setDouble(2, p.getIvaPorcentaje());
      ps.setDouble(3, p.getMarkupPorcentaje());
      ps.setString(4, p.getObservaciones());
      int filas = ps.executeUpdate();
      LOG.debug("UPSERT proveedor ejecutado: {} filas afectadas", filas);

      try (ResultSet rs = ps.getGeneratedKeys()) {
        if (rs.next()) {
          p.setId(rs.getInt(1));
          LOG.info("Proveedor guardado: '{}' -> id={}", p.getNombre(), p.getId());
          return p.getId();
        }
      }
      LOG.warn("UPSERT proveedor '{}' no devolvió ID generado", p.getNombre());
      return 0;
    } catch (SQLException e) {
      LOG.error("Error al guardar proveedor '{}'", p.getNombre(), e);
      throw e;
    }
  }

  private Proveedor mapear(ResultSet rs) throws SQLException {
    Proveedor p = new Proveedor();
    p.setId(rs.getInt("id"));
    p.setNombre(rs.getString("nombre"));
    p.setIvaPorcentaje(rs.getDouble("iva_porcentaje"));
    p.setMarkupPorcentaje(rs.getDouble("markup_porcentaje"));
    p.setObservaciones(rs.getString("observaciones"));
    return p;
  }

  public boolean eliminar(int id) throws SQLException {
    LOG.info("Eliminando proveedor id={}", id);
    String sql = "DELETE FROM proveedor WHERE id = ?";
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql)) {
      ps.setInt(1, id);
      boolean ok = ps.executeUpdate() > 0;
      if (ok) {
        LOG.info("Proveedor id={} eliminado", id);
      } else {
        LOG.warn("No se eliminó proveedor id={}: no existe", id);
      }
      return ok;
    } catch (SQLException e) {
      LOG.error("Error al eliminar proveedor id={}", id, e);
      throw e;
    }
  }
}
