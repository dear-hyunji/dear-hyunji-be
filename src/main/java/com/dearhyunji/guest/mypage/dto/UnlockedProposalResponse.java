package com.dearhyunji.guest.mypage.dto;

public record UnlockedProposalResponse(
        String proposalId,
        String title,
        String summary,
        String unlockedLabel,
        boolean reviewable,
        boolean reviewed
) {
}
