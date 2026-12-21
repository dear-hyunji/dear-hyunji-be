package com.dearhyunji.region.service.port;

public interface RegionAreaReader {

    /** 여행권역이 덮는 시·도·시·군·구. 목록이 없는 권역이면 아무 주소도 안이라고 하지 않는다. */
    RegionArea getArea(long regionId);
}
