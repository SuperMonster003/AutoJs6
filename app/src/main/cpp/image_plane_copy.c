#include <jni.h>
#include <stdint.h>
#include <string.h>
#include <android/bitmap.h>

// Result codes of copyRowsInternal, mirrored by ImagePlaneCopyNative.kt.
#define COPY_OK 0
#define COPY_NOT_DIRECT 1
#define COPY_BITMAP_INFO 2
#define COPY_BITMAP_FORMAT 3
#define COPY_GEOMETRY 4
#define COPY_BUFFER_TOO_SMALL 5
#define COPY_LOCK_PIXELS 6

// Copies the pixel rows of one RGBA_8888 image plane into an ARGB_8888 bitmap of the same width and height, one row after another,
// leaving out the padding at the end of each row of the plane (docs/screen-capture/ROADMAP.md P9.1). The bytes are copied as they are,
// like Bitmap.copyPixelsFromBuffer does. The buffer is only read through its address, so threads copying the same plane at the same
// time do not disturb each other. Returns COPY_OK, or one of the other codes when nothing was copied.
JNIEXPORT jint JNICALL
Java_org_autojs_autojs_core_image_ImagePlaneCopyNative_copyRowsInternal(
        JNIEnv *env, jclass clazz, jobject buffer, jint rowStride, jint pixelStride, jobject bitmap) {
    (void) clazz;
    const uint8_t *source = (const uint8_t *) (*env)->GetDirectBufferAddress(env, buffer);
    jlong capacity = (*env)->GetDirectBufferCapacity(env, buffer);
    if (source == NULL || capacity < 0) return COPY_NOT_DIRECT;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return COPY_BITMAP_INFO;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || pixelStride != 4) return COPY_BITMAP_FORMAT;
    if (info.width == 0 || info.height == 0 || rowStride <= 0) return COPY_GEOMETRY;

    size_t rowBytes = (size_t) info.width * 4u;
    if ((size_t) rowStride < rowBytes || info.stride < rowBytes) return COPY_GEOMETRY;
    // The last row of a plane may end without its padding.
    uint64_t needed = (uint64_t) (uint32_t) rowStride * (uint64_t) (info.height - 1u) + (uint64_t) rowBytes;
    if ((uint64_t) capacity < needed) return COPY_BUFFER_TOO_SMALL;

    void *pixels = NULL;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS || pixels == NULL) return COPY_LOCK_PIXELS;
    uint8_t *target = (uint8_t *) pixels;
    for (uint32_t y = 0; y < info.height; y++) {
        memcpy(target + (size_t) y * info.stride, source + (size_t) y * (size_t) rowStride, rowBytes);
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return COPY_OK;
}
