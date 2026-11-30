import PhotosUI
import UIKit

/// Uses the system picker; the app only receives the selected photo.
final class EventPhotoPicker: NSObject, PHPickerViewControllerDelegate {
    static let shared = EventPhotoPicker()
    private var completion: ((String?) -> Void)?

    func open(_ completion: @escaping (String?) -> Void) {
        guard self.completion == nil else { return }
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        guard var presenter = scenes.flatMap(\.windows).first(where: \.isKeyWindow)?.rootViewController else {
            completion(nil)
            return
        }
        while let presented = presenter.presentedViewController { presenter = presented }
        var config = PHPickerConfiguration()
        config.filter = .images
        config.selectionLimit = 1
        let picker = PHPickerViewController(configuration: config)
        picker.delegate = self
        self.completion = completion
        presenter.present(picker, animated: true)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let provider = results.first?.itemProvider else {
            completion = nil
            return
        }
        guard provider.canLoadObject(ofClass: UIImage.self) else { finish(nil); return }
        provider.loadObject(ofClass: UIImage.self) { [weak self] object, _ in
            guard let image = object as? UIImage else { self?.finish(nil); return }
            let width = image.size.width * image.scale
            let height = image.size.height * image.scale
            guard width > 0, height > 0, width * height <= 16_000_000 else { self?.finish(nil); return }
            let ratio = min(1, 960 / max(width, height))
            let format = UIGraphicsImageRendererFormat()
            format.scale = 1
            format.opaque = true
            let size = CGSize(width: width * ratio, height: height * ratio)
            let resized = UIGraphicsImageRenderer(size: size, format: format).image { context in
                UIColor.white.setFill()
                context.fill(CGRect(origin: .zero, size: size))
                image.draw(in: CGRect(origin: .zero, size: size))
            }
            for quality in [0.85, 0.65, 0.45] {
                if let data = resized.jpegData(compressionQuality: quality), data.count <= 135_000 {
                    self?.finish(data.base64EncodedString())
                    return
                }
            }
            self?.finish(nil)
        }
    }

    private func finish(_ value: String?) {
        DispatchQueue.main.async {
            let callback = self.completion
            self.completion = nil
            callback?(value)
        }
    }
}
