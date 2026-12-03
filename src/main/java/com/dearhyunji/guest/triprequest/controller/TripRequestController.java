package com.dearhyunji.guest.triprequest.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.guest.triprequest.dto.TripRequestCreatedResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;

@RestController
@RequestMapping("/api/trip-requests")
public class TripRequestController {

    private final TripRequestCommandService tripRequestCommandService;

    public TripRequestController(TripRequestCommandService tripRequestCommandService) {
        this.tripRequestCommandService = tripRequestCommandService;
    }

    // 새 자원이 생기므로 201. 본문은 id만 → 상세 정보는 GET /api/trip-requests/{id}(F-REQ-04)로 확인.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TripRequestCreatedResponse create(@AuthenticationPrincipal LoginUser loginUser,
            @RequestBody TripRequestInput input) {
        long id = tripRequestCommandService.create(loginUser.accountId(), input);
        return new TripRequestCreatedResponse(String.valueOf(id));
    }
}
