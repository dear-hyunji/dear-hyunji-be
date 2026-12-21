package com.dearhyunji.guest.wallet.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 거래 내역 조회만 MyBatis로 한다(SQL은 resources/mapper/wallet/WalletLedgerQueryMapper.xml).
 * 잔액 차감·원장 기록은 잠금이 필요한 쓰기라 JPA(WalletLedgerService)에 둔다.
 */
@Mapper
public interface WalletLedgerQueryMapper {

    /** 최신순 한 쪽. cursor(createdAt, id)가 있으면 그보다 앞선 행만, 되돌림 행은 원래 행 종류를 같이 읽는다. */
    List<LedgerRow> findPage(@Param("walletId") long walletId,
            @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
            @Param("cursorId") Long cursorId,
            @Param("limit") int limit);
}
