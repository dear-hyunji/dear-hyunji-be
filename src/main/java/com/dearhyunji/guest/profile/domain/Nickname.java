package com.dearhyunji.guest.profile.domain;

import java.util.regex.Pattern;

import com.dearhyunji.common.exception.ApiException;

// 닉네임 규칙을 한 곳에: 2~12자, 한글·영문·숫자.
// 중복은 허용(식별자가 아니라서 UNIQUE 없음, 체크리스트 D1).
public record Nickname(String value) {

    private static final Pattern ALLOWED = Pattern.compile("^[가-힣A-Za-z0-9]{2,12}$");

    public Nickname {
        if (value == null || !ALLOWED.matcher(value).matches()) {
            throw new ApiException(GuestProfileErrorCode.INVALID_NICKNAME);
        }
    }

    // 앞뒤 공백은 실수로 들어가는 경우가 많아서 잘라내고 검사.
    public static Nickname of(String raw) {
        return new Nickname(raw == null ? null : raw.strip());
    }
}
