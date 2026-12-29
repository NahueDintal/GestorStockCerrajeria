package com.cerrajeria.dao;

import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class ConexionDB {

  private static final Logger LOG = LoggerFactory.getLogger(ConexionDB.class);

  private static final Dotenv dotenv = Dotenv.configure()
      .ignoreIfMissing()
      .load();

  private static final String HOST = dotenv.get("DB_HOST", "localhost");
  private static final String PORT = dotenv.get("DB_PORT", "3306");
  private static final String DB   = dotenv.get("DB_NAME", "cerrajeria");

  private static final String URL = String.format(
      "jdbc:mariadb://%s:%s/%s?useUnicode=true&characterEncoding=utf8mb4" +
          "&socketTimeout=15000&connectTimeout=5000" +
          "&sessionVariables=innodb_lock_wait_timeout=10",
      HOST, PORT, DB);

  private static final String USER = dotenv.get("DB_USER", "cerrajeria");
  private static final String PASS = dotenv.get("DB_PASS", "");

  static {
    LOG.info("Configuración BD cargada: host={}, port={}, db={}, user={}",
        HOST, PORT, DB, USER);
    if (PASS == null || PASS.isEmpty()) {
      LOG.warn("DB_PASS está vacío: la conexión probablemente falle");
    }
  }

  private ConexionDB() {
  }

  public static Connection getConexion() throws SQLException {
    LOG.debug("Abriendo conexión JDBC: {}", URL);
    try {
      Connection cn = DriverManager.getConnection(URL, USER, PASS);
      cn.setAutoCommit(true);
      LOG.debug("Conexión JDBC establecida (autocommit=true)");
      return cn;
    } catch (SQLException e) {
      LOG.error("No se pudo conectar a la BD (host={}, port={}, db={}, user={}): {}",
          HOST, PORT, DB, USER, e.getMessage());
      throw e;
    }
  }
}
