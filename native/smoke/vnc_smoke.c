/* Host smoke test: connect, receive one full update, click, disconnect; repeat.
 * usage: VNC_PASSWORD=... vnc_smoke <host> <port> [cycles] */
#include <dirent.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <jpeglib.h>
#include <rfb/rfbclient.h>

static int jpeg_images;
static long area; /* pixels received in this cycle */

/* Linked with --wrap=jpeg_read_header to show the Tight JPEG path really ran. */
int __real_jpeg_read_header(j_decompress_ptr, boolean);
int __wrap_jpeg_read_header(j_decompress_ptr c, boolean r) {
    jpeg_images++;
    return __real_jpeg_read_header(c, r);
}

static char *password(rfbClient *c) { (void)c; return strdup(getenv("VNC_PASSWORD")); }
/* The first update can carry only pseudo-encodings, so count real pixels. */
static void rect(rfbClient *c, int x, int y, int w, int h) {
    (void)c; (void)x; (void)y;
    area += (long)w * h;
}

static int count_dir(const char *path) {
    DIR *d = opendir(path);
    int n = 0;
    if (!d) return -1;
    while (readdir(d)) n++;
    closedir(d);
    return n - 2;
}

static int cycle(const char *host, int port) {
    rfbClient *c = rfbGetClient(8, 3, 4);
    c->GetPassword = password;
    c->GotFrameBufferUpdate = rect;
    c->serverHost = strdup(host);
    c->serverPort = port;
    c->appData.encodingsString = "tight copyrect";
    c->appData.enableJPEG = TRUE;
    c->appData.qualityLevel = 5;
    area = 0;
    if (!rfbInitClient(c, NULL, NULL)) return 0; /* frees c on failure */

    int ok = 1;
    for (int i = 0; ok && area < (long)c->width * c->height && i < 100; i++) {
        int r = WaitForMessage(c, 100000);
        if (r < 0 || (r > 0 && !HandleRFBServerMessage(c))) ok = 0;
    }
    ok = ok && area >= (long)c->width * c->height &&
         SendPointerEvent(c, 100, 100, rfbButton1Mask) &&
         SendPointerEvent(c, 100, 100, 0);

    long lit = 0;
    for (long i = 0; i < (long)c->width * c->height * 4; i++) lit += c->frameBuffer[i] != 0;
    printf("  %dx%d, non-zero bytes %ld\n", c->width, c->height, lit);

    free(c->frameBuffer); /* rfbClientCleanup does not free this */
    c->frameBuffer = NULL;
    rfbClientCleanup(c);
    return ok && lit > 0;
}

int main(int argc, char **argv) {
    if (argc < 3 || !getenv("VNC_PASSWORD")) return 2;
    int cycles = argc > 3 ? atoi(argv[3]) : 20, passed = 0;
    int fds = count_dir("/proc/self/fd");
    for (int i = 0; i < cycles; i++) passed += cycle(argv[1], atoi(argv[2]));
    printf("cycles passed %d/%d, JPEG images decoded %d, fds %d -> %d, threads %d\n",
           passed, cycles, jpeg_images, fds, count_dir("/proc/self/fd"),
           count_dir("/proc/self/task"));
    return passed == cycles ? 0 : 1;
}
