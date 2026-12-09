package sie.siejuridicos.ayuda;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

// Contador de gasto del asistente de ayuda, por mes calendario (ver V89_4).
@Repository
public class AyudaUsoRepository {

    private final JdbcTemplate jdbc;

    public AyudaUsoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long costoMesActualMicroUsd() {
        Long costo = jdbc.query(
                "SELECT costo_micro_usd FROM ayuda_uso_mensual WHERE mes = date_trunc('month', CURRENT_DATE)::date",
                rs -> rs.next() ? rs.getLong(1) : 0L);
        return costo == null ? 0L : costo;
    }

    public void registrar(long tokensEntrada, long tokensSalida, long costoMicroUsd) {
        jdbc.update("""
                INSERT INTO ayuda_uso_mensual (mes, mensajes, tokens_entrada, tokens_salida, costo_micro_usd)
                VALUES (date_trunc('month', CURRENT_DATE)::date, 1, ?, ?, ?)
                ON CONFLICT (mes) DO UPDATE SET
                    mensajes = ayuda_uso_mensual.mensajes + 1,
                    tokens_entrada = ayuda_uso_mensual.tokens_entrada + EXCLUDED.tokens_entrada,
                    tokens_salida = ayuda_uso_mensual.tokens_salida + EXCLUDED.tokens_salida,
                    costo_micro_usd = ayuda_uso_mensual.costo_micro_usd + EXCLUDED.costo_micro_usd
                """, tokensEntrada, tokensSalida, costoMicroUsd);
    }
}
