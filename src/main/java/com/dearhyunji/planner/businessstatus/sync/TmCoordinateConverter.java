package com.dearhyunji.planner.businessstatus.sync;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import org.locationtech.proj4j.CRSFactory;
import org.locationtech.proj4j.CoordinateReferenceSystem;
import org.locationtech.proj4j.CoordinateTransform;
import org.locationtech.proj4j.CoordinateTransformFactory;
import org.locationtech.proj4j.ProjCoordinate;

/**
 * 인허가데이터 좌표(CRD_INFO_X·Y)를 WGS84 위경도로 바꾼다 (ADR-0006 3절).
 * 원천은 보정계수 미적용 Bessel 중부원점TM이다. EPSG 정의 파일 없이 proj4 파라미터를 직접 쓴다.
 */
public final class TmCoordinateConverter {

    static final String EPSG_5174 = "+proj=tmerc +lat_0=38 +lon_0=127.0028902777778 +k=1 +x_0=200000 +y_0=500000 "
            + "+ellps=bessel +units=m +no_defs +towgs84=-115.80,474.99,674.11,1.16,-2.31,-1.63,6.43";
    static final String EPSG_2097 = "+proj=tmerc +lat_0=38 +lon_0=127 +k=1 +x_0=200000 +y_0=500000 "
            + "+ellps=bessel +units=m +no_defs +towgs84=-115.80,474.99,674.11,1.16,-2.31,-1.63,6.43";
    private static final String WGS84 = "+proj=longlat +datum=WGS84 +no_defs";

    private final CoordinateReferenceSystem source;
    private final CoordinateReferenceSystem target;
    private final CoordinateTransformFactory transforms = new CoordinateTransformFactory();

    public TmCoordinateConverter() {
        this(EPSG_5174);
    }

    TmCoordinateConverter(String sourceParameters) {
        CRSFactory factory = new CRSFactory();
        this.source = factory.createFromParameters("SOURCE_TM", sourceParameters);
        this.target = factory.createFromParameters("WGS84", WGS84);
    }

    /** 좌표가 비었거나 숫자가 아니면 비운다. 좌표 없는 행은 도로명 주소로만 매칭된다. */
    public Optional<LatLng> toWgs84(String x, String y) {
        if (x == null || y == null || x.isBlank() || y.isBlank()) {
            return Optional.empty();
        }
        double tmX;
        double tmY;
        try {
            tmX = Double.parseDouble(x.trim());
            tmY = Double.parseDouble(y.trim());
        } catch (NumberFormatException invalid) {
            return Optional.empty();
        }
        // CoordinateTransform은 스레드 안전이 보장되지 않아 호출마다 만든다(생성 비용은 작다).
        CoordinateTransform transform = transforms.createTransform(source, target);
        ProjCoordinate result = new ProjCoordinate();
        transform.transform(new ProjCoordinate(tmX, tmY), result);
        if (Double.isNaN(result.x) || Double.isNaN(result.y)
                || result.y < -90 || result.y > 90 || result.x < -180 || result.x > 180) {
            return Optional.empty();
        }
        return Optional.of(new LatLng(
                BigDecimal.valueOf(result.y).setScale(8, RoundingMode.HALF_UP),
                BigDecimal.valueOf(result.x).setScale(8, RoundingMode.HALF_UP)));
    }

    public record LatLng(BigDecimal latitude, BigDecimal longitude) {
    }
}
