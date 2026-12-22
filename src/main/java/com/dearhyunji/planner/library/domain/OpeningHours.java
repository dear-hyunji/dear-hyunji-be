package com.dearhyunji.planner.library.domain;

import java.time.LocalTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * 한 요일의 영업 시간. 마감이 오픈보다 이르면 자정을 넘겨 다음 날 그 시각에 닫는다(예: 18:00~02:00).
 * 오픈과 마감이 같은 값은 받지 않는다. 24시간 영업은 00:00~23:59로 적는다.
 */
@Embeddable
public class OpeningHours {

    @Column(name = "open_time", nullable = false)
    private LocalTime open;

    @Column(name = "close_time", nullable = false)
    private LocalTime close;

    protected OpeningHours() {
    }

    public OpeningHours(LocalTime open, LocalTime close) {
        this.open = Objects.requireNonNull(open, "open").withSecond(0).withNano(0);
        this.close = Objects.requireNonNull(close, "close").withSecond(0).withNano(0);
        if (this.open.equals(this.close)) {
            throw new IllegalArgumentException("open and close must differ");
        }
    }

    public static OpeningHours of(String open, String close) {
        return new OpeningHours(LocalTime.parse(open), LocalTime.parse(close));
    }

    public LocalTime open() {
        return open;
    }

    public LocalTime close() {
        return close;
    }

    public boolean overnight() {
        return close.isBefore(open);
    }

    /** 이 요일에 문을 연 시각부터 그날 자정 전까지(자정을 넘기지 않으면 마감 전까지) 안에 있는지. */
    public boolean coversSameDay(LocalTime time) {
        return overnight() ? !time.isBefore(open) : !time.isBefore(open) && time.isBefore(close);
    }

    /** 자정을 넘기는 영업이 다음 날 새벽까지 이어지는 구간 안에 있는지. */
    public boolean coversNextDayEarly(LocalTime time) {
        return overnight() && time.isBefore(close);
    }

    public String label() {
        return open + "~" + close;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof OpeningHours hours && open.equals(hours.open) && close.equals(hours.close);
    }

    @Override
    public int hashCode() {
        return Objects.hash(open, close);
    }

    @Override
    public String toString() {
        return label();
    }
}
