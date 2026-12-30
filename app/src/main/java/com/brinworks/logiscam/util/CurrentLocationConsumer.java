package com.brinworks.logiscam.util;

import android.location.Location;

import java.util.function.Consumer;

/**
 * v0.5.4: {@code LocationManager.getCurrentLocation(...)} 결과를 받는 콜백입니다.
 *
 * <p>플랫폼은 위치를 얻지 못하면(시간 초과·공급자 꺼짐 등) 이 콜백을 <b>null로 부릅니다.</b>
 * Kotlin의 {@code override fun accept(location: Location)}으로 받으면 Kotlin이 넣는 널 검사에서
 * {@code NullPointerException: Parameter specified as non-null is null}이 나서 메인 스레드가 종료됩니다
 * (v0.5.3 브린폰 실기기 크래시: LocationAddressProvider.kt:209).
 * Java로 둔 이 클래스는 null을 그대로 받아 조용히 무시하므로 그 크래시가 나지 않습니다.
 */
final class CurrentLocationConsumer implements Consumer<Location> {

    /** 위치가 null이 아닐 때만 부르는 콜백입니다. */
    interface Sink {
        void onLocation(Location location);
    }

    private final Sink sink;

    CurrentLocationConsumer(Sink sink) {
        this.sink = sink;
    }

    @Override
    public void accept(Location location) {
        if (location == null) return;
        sink.onLocation(location);
    }
}
