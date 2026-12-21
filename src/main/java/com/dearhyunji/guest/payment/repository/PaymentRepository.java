package com.dearhyunji.guest.payment.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.payment.domain.Payment;
import com.dearhyunji.guest.payment.domain.PaymentStatus;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByGuestProfileIdAndIdempotencyKey(Long guestProfileId, String idempotencyKey);

    boolean existsByGuestProfileIdAndStatusIn(Long guestProfileId, Collection<PaymentStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    @Query("select p.id, p.amountWon from Payment p where p.id in :ids")
    List<Object[]> findAmountsWon(@Param("ids") Collection<Long> ids);

    @Query("select p.id from Payment p where p.status in :statuses and p.updatedAt < :before order by p.updatedAt, p.id")
    List<Long> findIdsByStatusUpdatedBefore(@Param("statuses") Collection<PaymentStatus> statuses,
            @Param("before") LocalDateTime before, Pageable pageable);
}
