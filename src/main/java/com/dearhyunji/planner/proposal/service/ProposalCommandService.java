package com.dearhyunji.planner.proposal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.triprequest.domain.TripRequestErrorCode;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.service.port.ProposalEligibility;
import com.dearhyunji.guest.triprequest.service.port.ProposalTarget;
import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalGate;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionReader;
import com.dearhyunji.planner.proposal.domain.BadgeKind;
import com.dearhyunji.planner.proposal.domain.BadgeSource;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalErrorCode;
import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto;
import com.dearhyunji.planner.proposal.dto.RouteResultResponse;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse.ItemValidation;
import com.dearhyunji.planner.proposal.repository.ProposalRef;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;
import com.dearhyunji.planner.proposal.service.assist.FitScorer;
import com.dearhyunji.planner.proposal.service.assist.FitScorer.SlotFact;
import com.dearhyunji.planner.proposal.service.assist.RouteEstimator;
import com.dearhyunji.planner.proposal.service.assist.SemanticCheck;
import com.dearhyunji.planner.proposal.service.assist.SemanticChecker;
import com.dearhyunji.planner.proposal.service.draft.DraftAssembler;
import com.dearhyunji.planner.proposal.service.draft.DraftContentCodec;

/**
 * 제안서 작성·임시저장·제출.
 * 의뢰서는 TripRequest Port(읽기 TripRequestReader, 사전 확인·제출 잠금 TripRequestProposalGate)로만 본다.
 */
@Service
public class ProposalCommandService {

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;
    private final DraftAssembler draftAssembler;
    private final DraftContentCodec draftContentCodec;
    private final ProposalValidator validator;
    private final TripRequestReader tripRequestReader;
    private final TripRequestProposalGate proposalGate;
    private final RegisteredRegionReader registeredRegionReader;
    private final SemanticChecker semanticChecker;
    private final FitScorer fitScorer;
    private final TransactionTemplate readTransaction;
    private final Clock clock;

    public ProposalCommandService(ProposalRepository proposalRepository,
            ProposalSlotRepository slotRepository,
            DraftAssembler draftAssembler,
            DraftContentCodec draftContentCodec,
            ProposalValidator validator,
            TripRequestReader tripRequestReader,
            TripRequestProposalGate proposalGate,
            RegisteredRegionReader registeredRegionReader,
            SemanticChecker semanticChecker,
            FitScorer fitScorer,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
        this.draftAssembler = draftAssembler;
        this.draftContentCodec = draftContentCodec;
        this.validator = validator;
        this.tripRequestReader = tripRequestReader;
        this.proposalGate = proposalGate;
        this.registeredRegionReader = registeredRegionReader;
        this.semanticChecker = semanticChecker;
        this.fitScorer = fitScorer;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.clock = clock;
    }

    /** 저장한 작업본이 있으면 그대로, 없으면 의뢰서 권역 기간만큼 빈 Day를 만들어 돌려준다(저장하지 않음). */
    @Transactional(readOnly = true)
    public ProposalDraftDto getDraft(long plannerId, long tripRequestId) {
        Optional<Proposal> existing = latest(plannerId, tripRequestId);
        TripRequestView view = view(tripRequestId, existing.map(Proposal::getRegionId), plannerId);
        if (existing.isPresent()) {
            Proposal proposal = existing.get();
            return draftAssembler.toDto(proposal.getId(), tripRequestId,
                    draftContentCodec.read(proposal.getDraftContent()), !isEditable(proposal, view));
        }
        requireCanPropose(view.tripRequestRegionId(), plannerId);
        return draftAssembler.toDto(null, tripRequestId, DraftContent.empty(dates(view)), false);
    }

    /** 작업본만 저장한다. 제출된 제안서여도 다시 제출하기 전까지 게스트에게 보이는 칸은 바뀌지 않는다. */
    @Transactional
    public ProposalDraftDto saveDraft(long plannerId, long tripRequestId, ProposalDraftDto request) {
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<Proposal> existing = latestRef(plannerId, tripRequestId)
                .map(ref -> proposalRepository.findForUpdateById(ref.id())
                        .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND)));
        TripRequestView view = view(tripRequestId, existing.map(Proposal::getRegionId), plannerId);
        existing.ifPresent(ProposalCommandService::requireEditableStatus);
        requireCanPropose(view.tripRequestRegionId(), plannerId);

        DraftContent previous = existing.map(proposal -> draftContentCodec.read(proposal.getDraftContent()))
                .orElse(null);
        DraftContent content = draftAssembler.assemble(plannerId, request, dates(view), previous, now);
        String json = draftContentCodec.write(content);

        Proposal proposal;
        if (existing.isPresent()) {
            proposal = existing.get();
            proposal.saveDraft(json, now);
        } else {
            proposal = insert(Proposal.draft(plannerId, tripRequestId, view.tripRequestRegionId(), view.regionId(),
                    json, now));
        }
        return draftAssembler.toDto(proposal.getId(), tripRequestId, content, false);
    }

    /**
     * 본문 작업본을 제출과 같은 규칙으로 검증만 한다. 저장하지 않으며, 저장한 작업본은 KAKAO_DIRECT 칸 snapshot을 이어 받는 데만 쓴다.
     * 고칠 수 없는 제안서(열람·마감)는 제출처럼 거절한다. AI 의미 검증(F-VER-04) 결과를 칸 배지에 합친다.
     */
    public ValidationResultResponse validate(long plannerId, ProposalDraftDto request) {
        LocalDateTime now = LocalDateTime.now(clock);
        CheckTarget target = readTransaction.execute(status -> checkTarget(plannerId, request, now));
        // AI 의미 검증은 DB 트랜잭션(연결)을 잡지 않은 채로 부른다.
        SemanticCheck semantic = semanticChecker.check(plannerId, target.view(), target.content());
        return readTransaction.execute(status -> validator.validate(plannerId, target.content(), semantic,
                target.view().excludedTransports(), now));
    }

    /**
     * 제출 전에 트랜잭션 밖에서 AI 의미 검증과 맞춤순 AI 점수를 받아 둔다. 제출은 잠금을 잡은 채 LLM을 기다리지 않도록 이 결과(캐시)만 쓴다.
     * 고칠 수 없는 제안서 같은 오류는 여기서 내지 않고 제출이 같은 기준으로 판단한다.
     */
    public void prepareSubmit(long plannerId, ProposalDraftDto request) {
        try {
            CheckTarget target = readTransaction.execute(
                    status -> checkTarget(plannerId, request, LocalDateTime.now(clock)));
            semanticChecker.check(plannerId, target.view(), target.content());
            fitScorer.aiScore(plannerId, target.view(), target.content());
        } catch (ApiException rejected) {
            // 제출이 잠근 뒤 최신 값으로 같은 오류를 낸다.
        }
    }

    /**
     * 동선 계산. validate처럼 본문 작업본을 서버 장소 정보로 채운 뒤 칸 사이 이동을 좌표로 추정한다. 저장하지 않는다.
     * 이동 시간은 LLM에 맡기지 않는다(지어낸 숫자 방지). 의뢰서에서 뺀 이동수단은 쓰지 않는다.
     */
    @Transactional(readOnly = true)
    public List<RouteResultResponse> route(long plannerId, ProposalDraftDto request) {
        CheckTarget target = checkTarget(plannerId, request, LocalDateTime.now(clock));
        return RouteEstimator.estimate(target.content(), target.view().excludedTransports());
    }

    /**
     * AI 장소 추천용 의뢰서. 고칠 수 있는 제안서면 의뢰서를, 열람·마감으로 더 고칠 수 없으면 빈 값을 준다.
     * 작성 화면을 열 때 함께 부르므로 잠긴 제안서에서도 화면이 깨지지 않게 오류 대신 빈 값이다.
     * 없는 의뢰서는 404, 내 의뢰서는 403 SELF_PROPOSAL.
     */
    @Transactional(readOnly = true)
    public Optional<TripRequestView> editableRequest(long plannerId, long tripRequestId) {
        Optional<Proposal> existing = latest(plannerId, tripRequestId);
        TripRequestView view = view(tripRequestId, existing.map(Proposal::getRegionId), plannerId);
        if (existing.isPresent() && !existing.get().getStatus().isEditable()) {
            return Optional.empty();
        }
        return switch (proposalGate.canPropose(view.tripRequestRegionId(), plannerId).reason()) {
            case ALLOWED -> Optional.of(view);
            case REQUEST_CLOSED -> Optional.empty();
            case REQUEST_NOT_FOUND -> throw new ApiException(CommonErrorCode.NOT_FOUND);
            case OWN_REQUEST -> throw new ApiException(TripRequestErrorCode.SELF_PROPOSAL);
        };
    }

    /** 검증·동선 계산 공통: 고칠 수 있는 제안서인지 확인하고 본문을 서버 장소 정보로 채운다. */
    private CheckTarget checkTarget(long plannerId, ProposalDraftDto request, LocalDateTime now) {
        long tripRequestId = parseRequestId(request.requestId());
        Optional<Proposal> existing = latest(plannerId, tripRequestId);
        TripRequestView view = view(tripRequestId, existing.map(Proposal::getRegionId), plannerId);
        existing.ifPresent(ProposalCommandService::requireEditableStatus);
        requireCanPropose(view.tripRequestRegionId(), plannerId);

        DraftContent previous = existing.map(proposal -> draftContentCodec.read(proposal.getDraftContent()))
                .orElse(null);
        return new CheckTarget(view, draftAssembler.assemble(plannerId, request, dates(view), previous, now));
    }

    private record CheckTarget(TripRequestView view, DraftContent content) {
    }

    /**
     * 작업본을 검증해 제출본(칸 행)으로 확정한다. 다시 제출하면 칸 행을 통째로 바꾼다.
     * checkAndLockForProposalSubmission이 의뢰서 행을 잠가 자동 마감·의뢰서 수정과 직렬화하고,
     * 제안서 행 잠금으로 같은 제안서의 임시저장·열람과 직렬화한다.
     */
    @Transactional
    public long submit(long plannerId, ProposalDraftDto request) {
        long tripRequestId = parseRequestId(request.requestId());
        LocalDateTime now = LocalDateTime.now(clock);
        // 잠그기 전에는 어느 권역 줄인지만 찾는다. 그사이 의뢰서가 고쳐져도 Gate가 잠근 뒤 최신 의뢰서·권역 줄을
        // 다시 읽어 판단하므로(#30) 같은 트랜잭션에서 읽어도 된다. 사라진 권역 줄은 Gate가 404로 막는다.
        TripRequestView requestView = view(tripRequestId,
                latestRef(plannerId, tripRequestId).map(ProposalRef::regionId), plannerId);
        long rowId = requestView.tripRequestRegionId();

        // 의뢰서 행을 먼저 잠그고(자동 마감·의뢰서 수정과 직렬화) 제안서 행을 잠근다. 잠근 뒤 읽은 값으로만 판단한다.
        ProposalTarget target = proposalGate.checkAndLockForProposalSubmission(rowId, plannerId);
        Proposal proposal = proposalRepository
                .findForUpdateByRegionRowAndPlanner(target.tripRequestRegionId(), plannerId)
                .orElse(null);
        if (proposal != null) {
            requireEditableStatus(proposal);
        }

        DraftContent previous = proposal == null ? null : draftContentCodec.read(proposal.getDraftContent());
        // 가린 칸이 하나도 없으면 전체 열기로 팔 칸이 없으니 가격도 0으로 맞춘다(QA 1222).
        DraftContent content = draftAssembler.assemble(plannerId, request,
                dates(target.startDate(), target.endDate()), previous, now).withFullPriceCapped();
        // 잠금 안에서는 LLM을 부르지 않고 prepareSubmit·검증 화면이 같은 내용으로 받아 둔 결과만 쓴다.
        SemanticCheck semantic = semanticChecker.cachedOnly(plannerId, requestView, content);
        ValidationResultResponse validation = validator.validate(plannerId, content, semantic,
                requestView.excludedTransports(), now);
        if (!validation.canSubmit()) {
            throw new ApiException(ProposalErrorCode.VALIDATION_FAILED.withMessage(validation.problems().getFirst()));
        }

        String json = draftContentCodec.write(content);
        if (proposal == null) {
            proposal = insert(Proposal.draft(plannerId, target.tripRequestId(), target.tripRequestRegionId(),
                    target.regionId(), json, now));
        }
        Map<String, ItemValidation> badges = validation.items().stream()
                .collect(Collectors.toMap(ItemValidation::itemId, Function.identity()));
        Map<String, PlaceVerificationStatus> verifications = validator.verifications(plannerId, content);
        proposal.submit(json, content.fullPrice(), fitScore(plannerId, requestView, content, badges), now);

        slotRepository.deleteByProposalId(proposal.getId());
        List<ProposalSlot> slots = new ArrayList<>();
        for (DraftContent.Day day : content.days()) {
            for (int i = 0; i < day.items().size(); i++) {
                DraftContent.Item item = day.items().get(i);
                ItemValidation badge = badges.get(item.id());
                slots.add(ProposalSlot.of(proposal.getId(), day, i + 1, item,
                        BadgeKind.valueOf(badge.kind()), BadgeSource.valueOf(badge.source()),
                        semantic.status() == SemanticCheck.Status.UNAVAILABLE,
                        verifications.get(item.id()), now));
            }
        }
        slotRepository.saveAll(slots);
        return proposal.getId();
    }

    /** 맞춤순 점수. 코드 점수는 제출본 배지로, AI 점수는 prepareSubmit이 같은 내용으로 받아 둔 값만 쓴다. */
    private int fitScore(long plannerId, TripRequestView requestView, DraftContent content,
            Map<String, ItemValidation> badges) {
        List<SlotFact> facts = new ArrayList<>();
        for (DraftContent.Day day : content.days()) {
            for (DraftContent.Item item : day.items()) {
                ItemValidation badge = badges.get(item.id());
                // 미검증 CHECK는 발견된 충돌이 아니다. 대응을 실제로 확인한 PASS·AI와 미해결 칸만 센다.
                boolean aiFlagged = "AI".equals(badge.source())
                        && (badge.needsResponse() || "PASS".equals(badge.kind()));
                facts.add(new SlotFact(day.day(), item.place().category(), aiFlagged,
                        aiFlagged && "PASS".equals(badge.kind())));
            }
        }
        int code = FitScorer.codeScore(requestView.purposes(), content.days().size(), facts);
        OptionalInt ai = fitScorer.cachedAiScore(plannerId, requestView, content);
        return FitScorer.combine(code, ai);
    }

    private Proposal insert(Proposal proposal) {
        try {
            return proposalRepository.saveAndFlush(proposal);
        } catch (DataIntegrityViolationException violation) {
            String constraint = constraintName(violation);
            if (constraint.contains("uk_proposals_region_row_planner")) {
                // 같은 플래너가 다른 탭에서 같은 권역 줄에 먼저 만들었다.
                throw new ApiException(ProposalErrorCode.ALREADY_PROPOSED);
            }
            if (constraint.contains("fk_proposals_trip_request")) {
                // 저장하는 사이 게스트가 의뢰서를 고치거나 지워 권역 줄이 사라졌다.
                throw new ApiException(ProposalErrorCode.INVALID_PROPOSAL_DRAFT
                        .withMessage("의뢰서 일정이 바뀌었어요. 새로고침한 뒤 다시 저장해 주세요."));
            }
            throw violation;
        }
    }

    private static String constraintName(DataIntegrityViolationException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                return violation.getConstraintName().toLowerCase(Locale.ROOT);
            }
        }
        return "";
    }

    private Optional<Proposal> latest(long plannerId, long tripRequestId) {
        return proposalRepository.findByPlannerIdAndTripRequestIdOrderByIdDesc(plannerId, tripRequestId)
                .stream()
                .findFirst();
    }

    private Optional<ProposalRef> latestRef(long plannerId, long tripRequestId) {
        return proposalRepository.findRefs(plannerId, tripRequestId).stream().findFirst();
    }

    /** 이미 쓴 제안서는 그 권역 줄로, 처음이면 플래너의 현재 활동 권역으로 의뢰서 권역 줄을 찾는다. */
    private TripRequestView view(long tripRequestId, Optional<Long> existingRegionId, long plannerId) {
        long regionId = existingRegionId
                .orElseGet(() -> registeredRegionReader.getRegisteredRegion(plannerId).regionId());
        return tripRequestReader.findForProposal(tripRequestId, regionId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
    }

    private void requireCanPropose(long tripRequestRegionId, long plannerId) {
        ProposalEligibility eligibility = proposalGate.canPropose(tripRequestRegionId, plannerId);
        switch (eligibility.reason()) {
            case ALLOWED -> {
            }
            case REQUEST_NOT_FOUND -> throw new ApiException(CommonErrorCode.NOT_FOUND);
            case REQUEST_CLOSED -> throw new ApiException(TripRequestErrorCode.REQUEST_CLOSED);
            case OWN_REQUEST -> throw new ApiException(TripRequestErrorCode.SELF_PROPOSAL);
        }
    }

    private boolean isEditable(Proposal proposal, TripRequestView view) {
        return proposal.getStatus().isEditable() && acceptsProposal(view);
    }

    boolean acceptsProposal(TripRequestView view) {
        return view.status() == TripRequestStatus.OPEN && LocalDateTime.now(clock).isBefore(view.autoCloseAt());
    }

    private static void requireEditableStatus(Proposal proposal) {
        if (!proposal.getStatus().isEditable()) {
            throw new ApiException(ProposalErrorCode.PROPOSAL_LOCKED);
        }
    }

    private static List<LocalDate> dates(TripRequestView view) {
        return DraftAssembler.dates(view);
    }

    private static List<LocalDate> dates(LocalDate startDate, LocalDate endDate) {
        return DraftAssembler.dates(startDate, endDate);
    }

    private static long parseRequestId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException | NullPointerException invalidId) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
    }
}
