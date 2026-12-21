package com.dearhyunji.guest.mypage.dto;

public record UnlockedProposalResponse(
        String proposalId,
        String tripRequestId,
        String title,
        String summary,
        String unlockedLabel,
        boolean reviewable,
        boolean reviewed
) {
}
