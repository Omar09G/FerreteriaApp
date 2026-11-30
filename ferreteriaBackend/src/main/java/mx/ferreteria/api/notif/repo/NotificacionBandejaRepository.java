package mx.ferreteria.api.notif.repo;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.ferreteria.api.notif.entity.NotificacionBandeja;

public interface NotificacionBandejaRepository extends JpaRepository<NotificacionBandeja, Long> {

    Page<NotificacionBandeja> findByUsuarioIdOrderByCreadaEnDesc(Integer usuarioId, Pageable pageable);

    long countByUsuarioIdAndLeidaEnIsNull(Integer usuarioId);

    Optional<NotificacionBandeja> findByBandejaIdAndUsuarioId(Long bandejaId, Integer usuarioId);

    @Modifying
    @Query("""
            update NotificacionBandeja b set b.leidaEn = :ahora
            where b.usuarioId = :usuarioId and b.leidaEn is null
            """)
    int marcarTodasLeidas(@Param("usuarioId") Integer usuarioId, @Param("ahora") Instant ahora);

    @Modifying
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Query(value = """
            WITH lote AS (
                SELECT bandeja_id
                FROM notif.notificacion_bandeja
                WHERE creada_en < :corte
                ORDER BY creada_en, bandeja_id
                LIMIT :limite
                FOR UPDATE SKIP LOCKED
            )
            DELETE FROM notif.notificacion_bandeja b
            USING lote
            WHERE b.bandeja_id = lote.bandeja_id
            """, nativeQuery = true)
    int purgarAnterioresA(@Param("corte") Instant corte, @Param("limite") int limite);

    @Modifying
    @Query("""
            delete from NotificacionBandeja b
            where b.usuarioId = :usuarioId and b.leidaEn is not null
            """)
    int eliminarLeidas(@Param("usuarioId") Integer usuarioId);
}
