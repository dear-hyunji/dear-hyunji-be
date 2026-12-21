package com.dearhyunji.guest.profile.domain;

// 약관 종류. 필수 3개는 동의 안 하면 가입 불가, 마케팅만 선택.
public enum TermsType {
    AGE_OVER_14(true),
    SERVICE_TERMS(true),
    PRIVACY_POLICY(true),
    MARKETING(false);

    // 현재 약관 버전. 약관이 바뀌면 이 값만 올리면 새 버전 동의 이력이 따로 쌓인다.
    public static final String CURRENT_VERSION = "2026-12-01";

    private final boolean required;

    TermsType(boolean required) {
        this.required = required;
    }

    public boolean required() {
        return required;
    }
}
