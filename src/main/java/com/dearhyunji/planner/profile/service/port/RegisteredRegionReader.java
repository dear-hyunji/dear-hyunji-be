package com.dearhyunji.planner.profile.service.port;

public interface RegisteredRegionReader {

    RegisteredRegionSnapshot getRegisteredRegion(long plannerId);
}
