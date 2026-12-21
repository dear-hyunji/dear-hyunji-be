package com.dearhyunji.guest.triprequest.dto;

import java.util.List;

public record ClarifyQuestionResponse(String id, String quote, String question, List<String> options) {
}
