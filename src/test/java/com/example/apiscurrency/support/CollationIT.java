package com.example.apiscurrency.support;

import com.example.apiscurrency.model.WeatherCache;
import com.example.apiscurrency.repository.WeatherCacheRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Nacio el 2026-11-28, con el paso de MySQL (Aiven) a Postgres.
 *
 * <p>En MySQL las columnas eran utf8mb4_0900_ai_ci: sin mayusculas y sin
 * tildes. WeatherService ya pasa la ciudad a minusculas antes de buscar, asi
 * que lo que de verdad dependia de la base eran las TILDES: 'cadiz' y 'cádiz'
 * eran la misma fila. Postgres compara exacto, y db/schema-postgres.sql lo
 * recupera con la collation ci_ai. Si alguien la quita, o deja que Hibernate
 * cree las tablas, estos tests se ponen rojos y ninguno de los demas se entera.
 *
 * <p>Se usa el repositorio, no SQL a mano: lo que se prueba es el parametro
 * tal como lo manda el driver JDBC (varchar), que es lo que hacia fallar a
 * citext con el otro driver (asyncpg, en pharma_back_py).
 */
class CollationIT extends CurrencyIntegrationTest {

    @Autowired
    private WeatherCacheRepository tabla;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void vacia() {
        jdbc.update("DELETE FROM weather_cache");
    }

    private WeatherCache fila(String ciudad) {
        WeatherCache w = new WeatherCache();
        w.setCity(ciudad);
        w.setTemperature(18.0);
        w.setFetchedAt(LocalDateTime.now());
        return w;
    }

    @Test
    void findByCity_no_distingue_tildes_ni_mayusculas() {
        tabla.save(fila("cádiz"));

        assertThat(tabla.findByCity("cadiz")).isPresent();
        assertThat(tabla.findByCity("CÁDIZ")).isPresent();
    }

    @Test
    void findByCity_no_encuentra_otra_ciudad() {
        // Control: una collation que lo dejara pasar todo tambien pondria en
        // verde el de arriba.
        tabla.save(fila("cádiz"));

        assertThat(tabla.findByCity("madrid")).isEmpty();
    }

    @Test
    void el_unique_de_city_tampoco_distingue_tildes() {
        tabla.saveAndFlush(fila("cádiz"));

        assertThatThrownBy(() -> tabla.saveAndFlush(fila("cadiz")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
