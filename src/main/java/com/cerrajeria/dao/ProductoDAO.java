package com.cerrajeria.dao;

import com.cerrajeria.model.Categoria;
import com.cerrajeria.model.Producto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ProductoDAO {

    private static final Logger LOG = LoggerFactory.getLogger(ProductoDAO.class);

    private static final String SELECT_BASE = """
            SELECT p.*, c.nombre AS categoria_nombre
            FROM producto p
            LEFT JOIN categoria c ON c.id = p.categoria_id
        """;

    public int insertar(Producto p) throws SQLException {
        LOG.info("Insertando producto: '{}' (marca={}, cat={})",
                p.getNombre(), p.getMarca(),
                p.getCategoria() == null ? "null" : p.getCategoria().getNombre());
        String sql = """
            INSERT INTO producto
            (nombre, marca, categoria_id, tipo, modelo, material,
             medidas, color, descripcion, proveedor, precio_costo, precio_venta,
             stock, stock_minimo, ubicacion, activo, fecha_alta, imagen, observaciones)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (Connection cn = ConexionDB.getConexion();
             PreparedStatement ps = cn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            llenar(ps, p);
            int filas = ps.executeUpdate();
            LOG.debug("INSERT producto ejecutado: {} filas afectadas", filas);

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    p.setId(rs.getInt(1));
                    LOG.info("Producto insertado: '{}' -> id={}", p.getNombre(), p.getId());
                    return p.getId();
                }
            }
            LOG.warn("INSERT producto '{}' no devolvió ID generado", p.getNombre());
            return -1;
        } catch (SQLException e) {
            LOG.error("Error al insertar producto '{}'", p.getNombre(), e);
            throw e;
        }
    }

    public boolean actualizar(Producto p) throws SQLException {
        LOG.info("Actualizando producto id={} ('{}')", p.getId(), p.getNombre());
        String sql = """
            UPDATE producto SET
                nombre=?, marca=?, categoria_id=?, tipo=?, modelo=?,
                material=?, medidas=?, color=?, descripcion=?, proveedor=?,
                precio_costo=?, precio_venta=?, stock=?, stock_minimo=?,
                ubicacion=?, activo=?, fecha_alta=?, imagen=?, observaciones=?
            WHERE id=?
        """;

        try (Connection cn = ConexionDB.getConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {

            llenar(ps, p);
            ps.setInt(20, p.getId());
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                LOG.info("Producto id={} actualizado correctamente", p.getId());
            } else {
                LOG.warn("UPDATE producto id={} no afectó ninguna fila (¿no existe?)", p.getId());
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Error al actualizar producto id={}", p.getId(), e);
            throw e;
        }
    }

    public boolean desactivar(int id) throws SQLException {
        LOG.info("Desactivando producto id={}", id);
        String sql = "UPDATE producto SET activo = 0 WHERE id = ?";
        try (Connection cn = ConexionDB.getConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, id);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                LOG.info("Producto id={} desactivado", id);
            } else {
                LOG.warn("No se pudo desactivar: producto id={} no existe", id);
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Error al desactivar producto id={}", id, e);
            throw e;
        }
    }

    public Producto buscarPorId(int id) throws SQLException {
        LOG.debug("Buscando producto id={}", id);
        String sql = SELECT_BASE + " WHERE p.id = ?";
        try (Connection cn = ConexionDB.getConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Producto p = mapear(rs);
                    LOG.debug("Producto id={} encontrado: '{}'", id, p.getNombre());
                    return p;
                }
            }
        } catch (SQLException e) {
            LOG.error("Error al buscar producto id={}", id, e);
            throw e;
        }
        LOG.warn("Producto id={} no encontrado", id);
        return null;
    }

    public List<Producto> listarActivos() throws SQLException {
        LOG.debug("Listando productos activos");
        String sql = SELECT_BASE + " WHERE p.activo = 1 ORDER BY p.nombre";
        List<Producto> lista = new ArrayList<>();
        try (Connection cn = ConexionDB.getConexion();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) lista.add(mapear(rs));
        } catch (SQLException e) {
            LOG.error("Error al listar productos activos", e);
            throw e;
        }
        LOG.info("Productos activos listados: {}", lista.size());
        return lista;
    }

    public List<Producto> listarTodos() throws SQLException {
        LOG.debug("Listando todos los productos");
        String sql = SELECT_BASE + " ORDER BY p.nombre";
        List<Producto> lista = new ArrayList<>();
        try (Connection cn = ConexionDB.getConexion();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) lista.add(mapear(rs));
        } catch (SQLException e) {
            LOG.error("Error al listar todos los productos", e);
            throw e;
        }
        LOG.info("Productos totales listados: {}", lista.size());
        return lista;
    }

    public List<Producto> buscar(String texto) throws SQLException {
        LOG.debug("Buscando productos por texto: '{}'", texto);
        String sql = SELECT_BASE + """
            WHERE p.activo = 1 AND (
                LOWER(p.nombre) LIKE ? OR
                LOWER(p.marca)  LIKE ? OR
                LOWER(p.modelo) LIKE ?
            )
            ORDER BY p.nombre
        """;
        String like = "%" + (texto == null ? "" : texto.toLowerCase()) + "%";
        List<Producto> lista = new ArrayList<>();
        try (Connection cn = ConexionDB.getConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setString(1, like);
            ps.setString(2, like);
            ps.setString(3, like);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) lista.add(mapear(rs));
            }
        } catch (SQLException e) {
            LOG.error("Error al buscar productos con texto '{}'", texto, e);
            throw e;
        }
        LOG.info("Búsqueda '{}' -> {} resultados", texto, lista.size());
        return lista;
    }

    private void llenar(PreparedStatement ps, Producto p) throws SQLException {
        ps.setString(1, p.getNombre());
        ps.setString(2, p.getMarca());
        if (p.getCategoria() == null) {
            ps.setNull(3, Types.INTEGER);
        } else {
            ps.setInt(3, p.getCategoria().getId());
        }
        ps.setString(4, p.getTipo());
        ps.setString(5, p.getModelo());
        ps.setString(6, p.getMaterial());
        ps.setString(7, p.getMedidas());
        ps.setString(8, p.getColor());
        ps.setString(9, p.getDescripcion());
        ps.setString(10, p.getProveedor());
        ps.setDouble(11, p.getPrecioCosto());
        ps.setDouble(12, p.getPrecioVenta());
        ps.setInt(13, p.getStock());
        ps.setInt(14, p.getStockMinimo());
        ps.setString(15, p.getUbicacion());
        ps.setBoolean(16, p.isActivo());
        ps.setDate(17, Date.valueOf(p.getFechaAlta() == null ? LocalDate.now() : p.getFechaAlta()));
        ps.setString(18, p.getImagen());
        ps.setString(19, p.getObservaciones());
    }

    private Producto mapear(ResultSet rs) throws SQLException {
        Producto p = new Producto();
        p.setId(rs.getInt("id"));
        p.setNombre(rs.getString("nombre"));
        p.setMarca(rs.getString("marca"));

        int catId = rs.getInt("categoria_id");
        if (!rs.wasNull() && catId > 0) {
            String catNombre = rs.getString("categoria_nombre");
            p.setCategoria(new Categoria(catId,
                catNombre == null ? "Sin categoría" : catNombre));
        } else {
            p.setCategoria(null);
        }

        p.setTipo(rs.getString("tipo"));
        p.setModelo(rs.getString("modelo"));
        p.setMaterial(rs.getString("material"));
        p.setMedidas(rs.getString("medidas"));
        p.setColor(rs.getString("color"));
        p.setDescripcion(rs.getString("descripcion"));
        p.setProveedor(rs.getString("proveedor"));
        p.setPrecioCosto(rs.getDouble("precio_costo"));
        p.setPrecioVenta(rs.getDouble("precio_venta"));
        p.setStock(rs.getInt("stock"));
        p.setStockMinimo(rs.getInt("stock_minimo"));
        p.setUbicacion(rs.getString("ubicacion"));
        p.setActivo(rs.getBoolean("activo"));

        Date f = rs.getDate("fecha_alta");
        p.setFechaAlta(f == null ? LocalDate.now() : f.toLocalDate());

        p.setImagen(rs.getString("imagen"));
        p.setObservaciones(rs.getString("observaciones"));
        return p;
    }
}
