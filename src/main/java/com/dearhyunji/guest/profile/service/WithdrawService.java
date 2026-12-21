package com.dearhyunji.guest.profile.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.auth.domain.Account;
import com.dearhyunji.auth.repository.AccountRepository;
import com.dearhyunji.auth.repository.OAuthIdentityRepository;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.payment.domain.PaymentStatus;
import com.dearhyunji.guest.payment.repository.PaymentRepository;
import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.domain.WithdrawErrorCode;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;

/**
 * F1308 회원 탈퇴. 행을 지우지 않고 비활성화한다(연쇄 삭제 없음).
 * 받은 제안서·열람·후기·원장·정산은 그대로 남아 정산 대조가 깨지지 않고, 작성자는 '(탈퇴한 사용자)'로 보인다.
 */
@Service
public class WithdrawService {

    private static final List<PaymentStatus> UNFINISHED = List.of(PaymentStatus.REQUESTED, PaymentStatus.UNKNOWN);

    private final AccountRepository accountRepository;
    private final OAuthIdentityRepository identityRepository;
    private final GuestProfileRepository profileRepository;
    private final PaymentRepository paymentRepository;
    private final TripRequestRepository tripRequestRepository;
    private final PlannerProfileReader plannerProfileReader;
    private final Clock clock;

    public WithdrawService(AccountRepository accountRepository, OAuthIdentityRepository identityRepository,
            GuestProfileRepository profileRepository, PaymentRepository paymentRepository,
            TripRequestRepository tripRequestRepository, PlannerProfileReader plannerProfileReader, Clock clock) {
        this.accountRepository = accountRepository;
        this.identityRepository = identityRepository;
        this.profileRepository = profileRepository;
        this.paymentRepository = paymentRepository;
        this.tripRequestRepository = tripRequestRepository;
        this.plannerProfileReader = plannerProfileReader;
        this.clock = clock;
    }

    @Transactional
    public void withdraw(long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        if (account.isWithdrawn()) {
            return;
        }
        if (plannerProfileReader.findByAccountId(accountId).isPresent()) {
            throw new ApiException(WithdrawErrorCode.PLANNER_PROFILE_EXISTS);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        // 프로필 행 잠금: 닉네임·지역 변경, 같은 계정의 탈퇴 두 번과 줄을 세운다.
        Optional<GuestProfile> profile = profileRepository.findForUpdateByAccountId(accountId);
        if (profile.isPresent()
                && paymentRepository.existsByGuestProfileIdAndStatusIn(profile.get().getId(), UNFINISHED)) {
            throw new ApiException(WithdrawErrorCode.PAYMENT_IN_PROGRESS);
        }
        // 엔티티 변경을 먼저 하고 일괄 UPDATE·DELETE는 뒤에 둔다. 일괄 쿼리가 영속성 컨텍스트를 비워서 순서가 바뀌면 변경이 사라진다.
        profile.ifPresent(found -> found.withdraw(now));
        account.withdraw(now);
        profile.ifPresent(found -> tripRequestRepository.closeAllOf(
                found.getId(), TripRequestStatus.OPEN, TripRequestStatus.CLOSED, now));
        identityRepository.deleteByAccountId(accountId);
    }
}
