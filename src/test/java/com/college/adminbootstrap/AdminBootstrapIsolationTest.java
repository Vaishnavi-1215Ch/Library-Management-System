package com.college.adminbootstrap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;

import com.college.library.LibraryManagementApplication;

class AdminBootstrapIsolationTest {

    @Test
    void bootstrapConfigurationStaysOutsideTheNormalApplicationScan() {
        String normalApplicationPackage = LibraryManagementApplication.class.getPackageName();

        assertFalse(isScannedFrom(normalApplicationPackage, AdminBootstrapApplication.class.getPackageName()));
        assertFalse(isScannedFrom(normalApplicationPackage, AdminBootstrapConfiguration.class.getPackageName()));
    }

    private static boolean isScannedFrom(String basePackage, String candidatePackage) {
        return candidatePackage.equals(basePackage) || candidatePackage.startsWith(basePackage + ".");
    }
}
