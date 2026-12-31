// Transmissor do Mac: captura a tela e escreve H.264 (Annex B) na saída, um quadro por escrita.
// Uso: tela <altura> <quadros por segundo> <bits por segundo>. Compilado por instalar.sh.
import CoreMedia
import Foundation
import ScreenCaptureKit
import VideoToolbox

setvbuf(stdout, nil, _IONBF, 0); signal(SIGPIPE, SIG_DFL)
let a = CommandLine.arguments; let alto = Int(a[1])!, fps = Int32(a[2])!, taxa = Int(a[3])!
func sai(_ s: String) -> Never { FileHandle.standardError.write((s + "\n").data(using: .utf8)!); exit(1) }
let marca: [UInt8] = [0, 0, 0, 1]

func escreve(_ d: Data) { d.withUnsafeBytes { p in var i = 0; while i < p.count { let n = write(1, p.baseAddress! + i, p.count - i); if n <= 0 { exit(0) }; i += n } } }
func quadro(_ b: CMSampleBuffer) {
    guard let dados = b.dataBuffer, let f = b.formatDescription else { return }
    var d = Data(capacity: dados.dataLength + 128)
    let an = (CMSampleBufferGetSampleAttachmentsArray(b, createIfNecessary: false) as? [[CFString: Any]])?.first
    if !((an?[kCMSampleAttachmentKey_NotSync] as? Bool) ?? false) { for ps in f.parameterSets { d += marca; d += ps } }
    guard var b = try? dados.dataBytes() else { return }
    // Troca o tamanho na frente de cada parte pela marca de início.
    var i = 0
    while i + 4 <= b.count { let n = b[i..<i + 4].reduce(0) { $0 << 8 | Int($1) }; b.replaceSubrange(i..<i + 4, with: marca); i += 4 + n }
    escreve(d + b)
}

final class Saida: NSObject, SCStreamOutput, SCStreamDelegate {
    var s: VTCompressionSession?
    func stream(_ st: SCStream, didStopWithError e: Error) { sai("parou: \(e.localizedDescription)") }
    func stream(_ st: SCStream, didOutputSampleBuffer b: CMSampleBuffer, of t: SCStreamOutputType) {
        guard let px = b.imageBuffer else { return }          // tela parada não manda imagem
        if s == nil {
            let spec = [kVTVideoEncoderSpecification_EnableLowLatencyRateControl: true] as CFDictionary
            VTCompressionSessionCreate(allocator: nil, width: Int32(CVPixelBufferGetWidth(px)), height: Int32(CVPixelBufferGetHeight(px)), codecType: kCMVideoCodecType_H264, encoderSpecification: spec, imageBufferAttributes: nil, compressedDataAllocator: nil, outputCallback: nil, refcon: nil, compressionSessionOut: &s)
            guard let s else { sai("sem codificador") }
            for (k, v) in [(kVTCompressionPropertyKey_RealTime, true as CFTypeRef), (kVTCompressionPropertyKey_AllowFrameReordering, false as CFTypeRef), (kVTCompressionPropertyKey_ProfileLevel, kVTProfileLevel_H264_High_AutoLevel as CFTypeRef),
                           (kVTCompressionPropertyKey_AverageBitRate, taxa as CFTypeRef), (kVTCompressionPropertyKey_ExpectedFrameRate, fps as CFTypeRef), (kVTCompressionPropertyKey_MaxKeyFrameInterval, 3600 as CFTypeRef)] { VTSessionSetProperty(s, key: k, value: v) }
        }
        VTCompressionSessionEncodeFrame(s!, imageBuffer: px, presentationTimeStamp: b.presentationTimeStamp, duration: .invalid, frameProperties: nil, infoFlagsOut: nil) { e, _, r in if e == 0, let r { quadro(r) } }
    }
}
if !CGPreflightScreenCaptureAccess() { CGRequestScreenCaptureAccess(); sai("sem permissão para gravar a tela") }
let saida = Saida(); var fluxo: SCStream?
Task {
    do {
        let c = try await SCShareableContent.excludingDesktopWindows(false, onScreenWindowsOnly: true)
        guard let t = c.displays.first(where: { $0.displayID == CGMainDisplayID() }) ?? c.displays.first else { sai("sem tela") }
        let f = SCStreamConfiguration(); let h = min(alto, t.height); f.height = h & ~1; f.width = (t.width * h / t.height) & ~1
        f.minimumFrameInterval = CMTime(value: 1, timescale: fps); f.pixelFormat = kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange; f.showsCursor = true; f.queueDepth = 4
        let s = SCStream(filter: SCContentFilter(display: t, excludingWindows: []), configuration: f, delegate: saida); fluxo = s
        try s.addStreamOutput(saida, type: .screen, sampleHandlerQueue: DispatchQueue(label: "tela", qos: .userInteractive)); try await s.startCapture()
    } catch { sai(error.localizedDescription) }
}
dispatchMain()
