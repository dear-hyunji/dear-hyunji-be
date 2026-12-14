package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.triprequest.service.port.TripRequestOwnerReader;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class TripRequestOwnerAdapterTest {

    @Autowired
    TripRequestOwnerReader ownerReader;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Test
    void 의뢰서_주인_프로필_ID를_주고_없는_의뢰서면_빈_값() {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "owner-reader");
        long profileId = guestFixture.guestProfile("owner-reader");
        LocalDate start = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);
        long tripId = tripRequestCommandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), start, start.plusDays(1))),
                1, 0, List.of("먹거리"), 0, List.of(), "", List.of(), null));

        assertThat(ownerReader.findOwnerGuestProfileId(tripId)).contains(profileId);
        assertThat(ownerReader.findOwnerGuestProfileId(Long.MAX_VALUE)).isEmpty();
    }
}
