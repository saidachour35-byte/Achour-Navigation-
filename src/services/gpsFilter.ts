import { VehiclePosition, GpsDiagnostics } from '../types';

export class GpsFilterEngine {
  private lat = 0;
  private lng = 0;
  private variance = -1; // -1 = uninitialized
  private speedMps = 0;
  private smoothedBearing = 0;
  private lastUpdateMs = 0;
  private lastRawMs = 0;

  private readonly processNoise = 2.5; // meters^2 / sec
  private readonly maxExtrapolationMs = 3500;
  private readonly maxSpeedMps = 60; // ~216 km/h

  // Diagnostics tracking
  private lastRawLat = 0;
  private lastRawLng = 0;
  private lastRawSpeed = 0;
  private smootherActive = true;

  constructor() {
    this.reset();
  }

  public reset(): void {
    this.variance = -1;
    this.lat = 0;
    this.lng = 0;
    this.speedMps = 0;
    this.smoothedBearing = 0;
    this.lastUpdateMs = 0;
    this.lastRawMs = 0;
  }

  public setSmootherActive(active: boolean): void {
    this.smootherActive = active;
  }

  public isSmootherActive(): boolean {
    return this.smootherActive;
  }

  public processRawGps(
    rawLat: number,
    rawLng: number,
    rawBearing: number,
    rawSpeedKmh: number,
    rawAccuracy = 15,
    timestamp = Date.now()
  ): VehiclePosition {
    this.lastRawLat = rawLat;
    this.lastRawLng = rawLng;
    this.lastRawSpeed = rawSpeedKmh;

    if (!this.smootherActive) {
      // Direct passthrough without filter
      this.lat = rawLat;
      this.lng = rawLng;
      this.speedMps = rawSpeedKmh / 3.6;
      this.smoothedBearing = rawBearing;
      this.lastUpdateMs = timestamp;
      this.lastRawMs = timestamp;

      return {
        lat: rawLat,
        lng: rawLng,
        bearing: rawBearing,
        speedKmh: rawSpeedKmh,
        accuracyMeters: rawAccuracy,
        isExtrapolated: false,
        confidence: Math.max(0.1, 1 - rawAccuracy / 50),
        timestamp,
      };
    }

    // First measurement initialization
    if (this.variance < 0) {
      this.lat = rawLat;
      this.lng = rawLng;
      this.variance = rawAccuracy * rawAccuracy;
      this.lastUpdateMs = timestamp;
      this.lastRawMs = timestamp;
      this.speedMps = rawSpeedKmh / 3.6;
      this.smoothedBearing = rawBearing;

      return {
        lat: this.lat,
        lng: this.lng,
        bearing: this.smoothedBearing,
        speedKmh: rawSpeedKmh,
        accuracyMeters: rawAccuracy,
        isExtrapolated: false,
        confidence: 0.9,
        timestamp,
      };
    }

    const dtSec = Math.max(0.01, (timestamp - this.lastUpdateMs) / 1000);
    this.lastUpdateMs = timestamp;
    this.lastRawMs = timestamp;

    // Check for erroneous teleport jumps
    const jumpDist = this.distanceMeters(this.lat, this.lng, rawLat, rawLng);
    const impliedSpeed = jumpDist / dtSec;

    if (impliedSpeed > this.maxSpeedMps && rawAccuracy > 25) {
      // Reject bad jump, extrapolate
      return this.extrapolate(timestamp);
    }

    // Kalman Prediction
    this.variance += dtSec * this.processNoise;

    // Kalman Measurement Update
    const measurementVariance = Math.max(1, rawAccuracy * rawAccuracy);
    const kalmanGain = this.variance / (this.variance + measurementVariance);

    this.lat += kalmanGain * (rawLat - this.lat);
    this.lng += kalmanGain * (rawLng - this.lng);
    this.variance *= 1 - kalmanGain;

    // Smooth speed
    const measuredMps = rawSpeedKmh / 3.6;
    this.speedMps = this.speedMps * 0.35 + measuredMps * 0.65;

    // Smooth bearing using circular interpolation
    if (this.speedMps > 1.0) {
      this.smoothedBearing = this.smoothAngle(this.smoothedBearing, rawBearing, 0.4);
    }

    const confidence = Math.max(0.2, Math.min(1.0, 1 - Math.sqrt(this.variance) / 40));

    return {
      lat: this.lat,
      lng: this.lng,
      bearing: Math.round(this.smoothedBearing),
      speedKmh: Math.round(this.speedMps * 3.6),
      accuracyMeters: Math.round(Math.sqrt(this.variance)),
      isExtrapolated: false,
      confidence,
      timestamp,
    };
  }

  /**
   * Dead reckoning extrapolation between GPS update intervals (e.g. 1Hz on Chinese head units)
   */
  public extrapolate(currentTime = Date.now()): VehiclePosition {
    if (this.variance < 0) {
      return {
        lat: 0,
        lng: 0,
        bearing: 0,
        speedKmh: 0,
        accuracyMeters: 999,
        isExtrapolated: true,
        confidence: 0,
        timestamp: currentTime,
      };
    }

    const dtMs = currentTime - this.lastUpdateMs;
    const gpsAgeMs = currentTime - this.lastRawMs;

    // Stop extrapolation if signal is dead for too long
    if (gpsAgeMs > this.maxExtrapolationMs || this.speedMps < 0.5) {
      return {
        lat: this.lat,
        lng: this.lng,
        bearing: Math.round(this.smoothedBearing),
        speedKmh: 0,
        accuracyMeters: Math.round(Math.sqrt(this.variance) + (gpsAgeMs / 1000) * 4),
        isExtrapolated: true,
        confidence: Math.max(0.05, 0.8 - (gpsAgeMs / this.maxExtrapolationMs) * 0.7),
        timestamp: currentTime,
      };
    }

    const dtSec = dtMs / 1000;
    this.lastUpdateMs = currentTime;

    const distanceMeters = this.speedMps * dtSec;
    const bearingRad = (this.smoothedBearing * Math.PI) / 180;
    const deltaLat = (distanceMeters * Math.cos(bearingRad)) / 111139;
    const deltaLng =
      (distanceMeters * Math.sin(bearingRad)) / (111139 * Math.cos((this.lat * Math.PI) / 180));

    this.lat += deltaLat;
    this.lng += deltaLng;
    this.variance += dtSec * this.processNoise;

    return {
      lat: this.lat,
      lng: this.lng,
      bearing: Math.round(this.smoothedBearing),
      speedKmh: Math.round(this.speedMps * 3.6),
      accuracyMeters: Math.round(Math.sqrt(this.variance)),
      isExtrapolated: true,
      confidence: Math.max(0.2, 0.9 - (gpsAgeMs / 3000) * 0.4),
      timestamp: currentTime,
    };
  }

  public getDiagnostics(): GpsDiagnostics {
    const jitter = this.distanceMeters(this.lat, this.lng, this.lastRawLat, this.lastRawLng);
    const latency = Date.now() - this.lastRawMs;

    return {
      rawLat: Number(this.lastRawLat.toFixed(6)),
      rawLng: Number(this.lastRawLng.toFixed(6)),
      rawSpeed: Math.round(this.lastRawSpeed),
      filteredLat: Number(this.lat.toFixed(6)),
      filteredLng: Number(this.lng.toFixed(6)),
      filteredSpeed: Math.round(this.speedMps * 3.6),
      jitterMeters: Math.round(jitter * 10) / 10,
      latencyMs: latency,
      smootherActive: this.smootherActive,
      deadReckoningActive: latency > 300 && this.speedMps > 1,
    };
  }

  private smoothAngle(current: number, target: number, alpha: number): number {
    let diff = (target - current) % 360;
    if (diff < -180) diff += 360;
    if (diff > 180) diff -= 360;
    return (current + diff * alpha + 360) % 360;
  }

  private distanceMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
    const R = 6371000;
    const dLat = ((lat2 - lat1) * Math.PI) / 180;
    const dLon = ((lon2 - lon1) * Math.PI) / 180;
    const a =
      Math.sin(dLat / 2) * Math.sin(dLat / 2) +
      Math.cos((lat1 * Math.PI) / 180) *
        Math.cos((lat2 * Math.PI) / 180) *
        Math.sin(dLon / 2) *
        Math.sin(dLon / 2);
    const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return R * c;
  }
}
