package com.dearhyunji.region.service.port;

public interface RegionReader {

    // 이미 저장된 참조를 조회한다. 데이터가 사라졌다면 REGION_NOT_FOUND(404).
    RegionSnapshot getRegion(long regionId);

    // 사용자 입력으로 새로 선택할 권역을 검증한다. 없음·비활성·상위 그룹은 REGION_INVALID(400).
    RegionSnapshot getSelectableRegion(long regionId);
}
