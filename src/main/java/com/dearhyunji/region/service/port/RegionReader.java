package com.dearhyunji.region.service.port;

public interface RegionReader {

    RegionSnapshot getRegion(long regionId);

    RegionSnapshot getSelectableRegion(long regionId);
}
