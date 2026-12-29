package com.cerrajeria.dao;

import com.cerrajeria.model.Categoria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CategoriaDAO {

  private static final Logger LOG = LoggerFactory.getLogger(CategoriaDAO.class);

  public List<Categoria> listar() throws SQLException {
    LOG.debug("Listando categorías");
    String sql = "SELECT id, nombre FROM categoria ORDER BY nombre";
    List<Categoria> lista = new ArrayList<>();
    try (Connection cn = ConexionDB.getConexion();
        PreparedStatement ps = cn.prepareStatement(sql);
        ResultSet rs = ps.executeQuery()) {
      while (rs.next()) {
        lista.add(new Categoria(rs.getInt("id"), rs.getString("nombre")));
      }
    } catch (SQLException e) {
      LOG.error("Error al listar categorías", e);
      throw e;
    }
    LOG.info("Categorías listadas: {}", lista.size());
    return lista;
  }
}
