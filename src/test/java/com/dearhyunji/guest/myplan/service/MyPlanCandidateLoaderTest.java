package com.dearhyunji.guest.myplan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.dearhyunji.guest.myplan.service.port.MyPlanSlot;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlotReader;
import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.proposal.service.port.ProposalCard;
import com.dearhyunji.guest.proposal.service.port.ProposalCardReader;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.region.domain.RegionType;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

class MyPlanCandidateLoaderTest {

    private static final long GUEST = 7L;
    private static final long REQUEST = 100L;
    private static final LocalDate START = LocalDate.of(2026, 12, 24);

    private final UnlockRepository unlockRepository = mock(UnlockRepository.class);
    private final MyPlanSlotReader slotReader = mock(MyPlanSlotReader.class);
    private final ProposalCardReader cardReader = mock(ProposalCardReader.class);
    private final RegionReader regionReader = mock(RegionReader.class);
    private final MyPlanCandidateLoader loader = new MyPlanCandidateLoader(unlockRepository, slotReader, cardReader,
            regionReader);
    private final TripRequest request = mock(TripRequest.class);

    @BeforeEach
    void setUp() {
        when(request.getId()).thenReturn(REQUEST);
        when(request.getStartDate()).thenReturn(START);
        when(request.getEndDate()).thenReturn(START.plusDays(1));
        when(cardReader.getProposalCards(anyCollection())).thenAnswer(invocation -> {
            Map<Long, ProposalCard> cards = new HashMap<>();
            for (Object id : (Collection<?>) invocation.getArgument(0)) {
                cards.put((Long) id, new ProposalCard(11L, 2));
            }
            return cards;
        });
        when(regionReader.getRegion(anyLong()))
                .thenReturn(new RegionSnapshot(11L, "SEOUL_NE", "서울 동북권", RegionType.TRAVEL_ZONE, 1L, "SEOUL", "서울", true));
    }

    @Test
    void 결제_전이어도_공개_칸은_후보로_고를_수_있고_가린_칸은_못_고른다() {
        when(unlockRepository.findByGuestProfileIdAndTripRequestIdOrderById(GUEST, REQUEST)).thenReturn(List.of());
        when(slotReader.getSubmittedSlotsOfTripRequest(REQUEST)).thenReturn(List.of(
                slot(1L, 50L, false, "10:00"),
                slot(2L, 50L, true, "12:00")));

        MyPlanCandidates candidates = loader.load(GUEST, request);

        assertThat(candidates.all()).extracting(c -> c.slot().slotId(), MyPlanCandidates.Candidate::selectable)
                .containsExactly(tuple(1L, true),
                        tuple(2L, false));
        verify(slotReader, never()).getSubmittedSlots(any());
    }

    @Test
    void 연_제안서는_한_번만_들어가고_연_칸만_고를_수_있다() {
        Unlock opened = Unlock.slot(GUEST, 50L, 2L, 9L, REQUEST, 5L, PlanType.BASIC, 5000, 10L, "k", "h",
                LocalDateTime.of(2026, 12, 21, 10, 0));
        when(unlockRepository.findByGuestProfileIdAndTripRequestIdOrderById(GUEST, REQUEST)).thenReturn(List.of(opened));
        List<MyPlanSlot> proposal50 = List.of(slot(1L, 50L, false, "10:00"), slot(2L, 50L, true, "12:00"),
                slot(3L, 50L, true, "14:00"));
        when(slotReader.getSubmittedSlots(anyCollection())).thenReturn(proposal50);
        when(slotReader.getSubmittedSlotsOfTripRequest(REQUEST)).thenReturn(
                List.of(proposal50.get(0), proposal50.get(1), proposal50.get(2), slot(4L, 60L, false, "09:00")));

        MyPlanCandidates candidates = loader.load(GUEST, request);

        assertThat(candidates.all()).extracting(c -> c.slot().slotId(), MyPlanCandidates.Candidate::selectable)
                .containsExactly(tuple(4L, true),
                        tuple(1L, true),
                        tuple(2L, true),
                        tuple(3L, false));
    }

    private static MyPlanSlot slot(long slotId, long proposalId, boolean blind, String time) {
        return new MyPlanSlot(slotId, proposalId, START, time, PlaceCategory.RESTAURANT, blind, blind ? "힌트" : "",
                "장소" + slotId, null, null, "kakao-" + slotId, "");
    }
}
