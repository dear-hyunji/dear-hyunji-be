package com.dearhyunji.planner.profile.service.port;

public interface LibraryRegistrationLocker {

    void lockForLibraryRegistration(long plannerId);
}
