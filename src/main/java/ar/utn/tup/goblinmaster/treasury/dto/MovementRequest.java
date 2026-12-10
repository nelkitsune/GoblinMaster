package ar.utn.tup.goblinmaster.treasury.dto;

import ar.utn.tup.goblinmaster.treasury.MovementType;
import ar.utn.tup.goblinmaster.treasury.money.Denomination;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Una operación de la tesorería. Qué monederos lleva cada tipo:
 * <ul>
 *   <li>DEPOSIT: {@code targetWalletId}. WITHDRAWAL: {@code sourceWalletId}.</li>
 *   <li>TRANSFER: los dos, distintos.</li>
 *   <li>EXCHANGE: {@code sourceWalletId}, con {@code exchangeFrom}, {@code exchangeTo} y
 *       {@code exchangeAmount} (entero; vacío = todas las monedas de {@code exchangeFrom}).</li>
 *   <li>ADJUSTMENT (director): uno de los dos; origen = egreso, destino = ingreso.</li>
 *   <li>THEFT (director): {@code sourceWalletId} (la víctima) y, opcional, {@code targetWalletId}
 *       (el ladrón); sin destino, el dinero desaparece. Con {@code perception}, el backend decide
 *       si el jugador se da cuenta; si no, el robo queda oculto para los jugadores.</li>
 * </ul>
 * Las correcciones van por su propio endpoint.
 */
public record MovementRequest(
        @NotNull(message = "{validation.treasury.type.required}") MovementType type,
        Long sourceWalletId,
        Long targetWalletId,
        CoinsInput coins,
        Denomination exchangeFrom,
        Denomination exchangeTo,
        @Pattern(regexp = "\\d{1,16}", message = "{validation.treasury.exchangeAmount.pattern}") String exchangeAmount,
        @Size(max = 255, message = "{validation.treasury.reason.size}") String description,
        /** Solo en un robo (THEFT), opcional: sin tirada, el jugador no se da cuenta. */
        @Valid PerceptionInput perception
) {}
