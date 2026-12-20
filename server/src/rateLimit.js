import {
  PREAUTH_RATE_MAX_BUCKETS,
  PREAUTH_RATE_MAX_REQUESTS,
  RATE_MAX_BUCKETS,
  RATE_MAX_REQUESTS,
  RATE_WINDOW_MS
} from './config.js';
import { getClientIp } from './http.js';

const userRateBuckets = new Map(); // userId -> { count, resetAt }
const preAuthRateBuckets = new Map(); // clientIp -> { count, resetAt }

export const reportSubmitBuckets = new Map(); // ipHash -> { count, resetAt }
export const reportUpvoteBuckets = new Map(); // ipHash -> { count, resetAt }
export const reportCommentBuckets = new Map(); // ipHash:reportId -> { count, resetAt }
export const adminMutationBuckets = new Map(); // adminUserId -> { count, resetAt }
export const recentReportFingerprints = new Map(); // fingerprint -> expiresAt
export const recentUpvotes = new Map(); // ipHash:reportId -> expiresAt

export function pruneExpiringMap(map, maxSize, now) {
  if (map.size <= maxSize) return;
  for (const [k, exp] of map.entries()) {
    if (exp <= now) map.delete(k);
  }
}

export function isWindowBucketLimited(bucketMap, maxRequests, key, now) {
  const bucket = bucketMap.get(key);
  if (!bucket || bucket.resetAt <= now) {
    return { allowed: true, retryAfterSec: 0 };
  }
  if (bucket.count >= maxRequests) {
    return { allowed: false, retryAfterSec: Math.max(1, Math.ceil((bucket.resetAt - now) / 1000)) };
  }
  return { allowed: true, retryAfterSec: 0 };
}

export function checkWindowBucketLimit(bucketMap, maxBuckets, maxRequests, windowMs, key, now) {
  if (bucketMap.size > maxBuckets) {
    for (const [k, bucket] of bucketMap.entries()) {
      if (bucket.resetAt <= now) bucketMap.delete(k);
    }
  }
  let bucket = bucketMap.get(key);
  if (!bucket || bucket.resetAt <= now) {
    bucket = { count: 1, resetAt: now + windowMs };
    bucketMap.set(key, bucket);
    return { allowed: true, retryAfterSec: 0 };
  }
  bucket.count += 1;
  if (bucket.count > maxRequests) {
    return { allowed: false, retryAfterSec: Math.max(1, Math.ceil((bucket.resetAt - now) / 1000)) };
  }
  return { allowed: true, retryAfterSec: 0 };
}

export function checkBucketLimit(bucketMap, maxBuckets, maxRequests, key, now) {
  return checkWindowBucketLimit(bucketMap, maxBuckets, maxRequests, RATE_WINDOW_MS, key, now);
}

export function checkRateLimit(userId, now) {
  return checkBucketLimit(userRateBuckets, RATE_MAX_BUCKETS, RATE_MAX_REQUESTS, userId, now);
}

export function checkPreAuthRateLimit(request, now) {
  return checkBucketLimit(
    preAuthRateBuckets,
    PREAUTH_RATE_MAX_BUCKETS,
    PREAUTH_RATE_MAX_REQUESTS,
    getClientIp(request),
    now
  );
}
