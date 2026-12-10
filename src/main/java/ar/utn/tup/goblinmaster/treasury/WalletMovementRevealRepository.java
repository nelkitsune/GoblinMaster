package ar.utn.tup.goblinmaster.treasury;

import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;

/** Solo alta y consultas: una revelación no se edita ni se borra. */
public interface WalletMovementRevealRepository extends Repository<WalletMovementReveal, Long> {

    WalletMovementReveal save(WalletMovementReveal reveal);

    boolean existsByMovementId(Long movementId);

    List<WalletMovementReveal> findByMovementIdIn(Collection<Long> movementIds);
}
