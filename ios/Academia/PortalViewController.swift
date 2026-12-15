import UIKit
import WebKit

/// App de iPhone de la Academia Santander.
/// Muestra el portal de capacitación. El contenido va dentro de una capa "segura" de iOS
/// (la misma que usan los campos de contraseña), que sale en negro en capturas y grabaciones.
/// Además, si se graba o se duplica la pantalla, el contenido se tapa.
final class PortalViewController: UIViewController, WKNavigationDelegate, WKUIDelegate {
    private let urlApp = URL(string: "https://mahuaman-hash.github.io/academia/")!
    private let hostApp = "mahuaman-hash.github.io"
    private let rojo = UIColor(red: 236 / 255, green: 0, blue: 0, alpha: 1)

    private var web: WKWebView!
    private let tapa = UILabel()

    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = rojo

        let conf = WKWebViewConfiguration()
        conf.allowsInlineMediaPlayback = true
        conf.mediaTypesRequiringUserActionForPlayback = []
        conf.websiteDataStore = .default()
        web = WKWebView(frame: .zero, configuration: conf)
        web.navigationDelegate = self
        web.uiDelegate = self
        web.allowsLinkPreview = false
        web.allowsBackForwardNavigationGestures = true
        web.isOpaque = false
        web.backgroundColor = UIColor(red: 243 / 255, green: 242 / 255, blue: 245 / 255, alpha: 1)
        web.scrollView.contentInsetAdjustmentBehavior = .never

        // Contenedor protegido ante capturas (si iOS no lo ofrece, se usa uno normal)
        let contenedor = PortalViewController.contenedorSeguro()
        contenedor.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(contenedor)
        NSLayoutConstraint.activate([
            contenedor.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor),
            contenedor.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            contenedor.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            contenedor.trailingAnchor.constraint(equalTo: view.trailingAnchor)
        ])
        web.translatesAutoresizingMaskIntoConstraints = false
        contenedor.addSubview(web)
        NSLayoutConstraint.activate([
            web.topAnchor.constraint(equalTo: contenedor.topAnchor),
            web.bottomAnchor.constraint(equalTo: contenedor.bottomAnchor),
            web.leadingAnchor.constraint(equalTo: contenedor.leadingAnchor),
            web.trailingAnchor.constraint(equalTo: contenedor.trailingAnchor)
        ])

        // Tapa para grabación o duplicado de pantalla
        tapa.text = "🔒 Contenido protegido"
        tapa.textColor = .white
        tapa.font = .boldSystemFont(ofSize: 20)
        tapa.textAlignment = .center
        tapa.backgroundColor = UIColor(red: 0.11, green: 0.11, blue: 0.12, alpha: 1)
        tapa.isHidden = true
        tapa.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(tapa)
        NSLayoutConstraint.activate([
            tapa.topAnchor.constraint(equalTo: view.topAnchor),
            tapa.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            tapa.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            tapa.trailingAnchor.constraint(equalTo: view.trailingAnchor)
        ])
        NotificationCenter.default.addObserver(self, selector: #selector(revisarGrabacion),
                                               name: UIScreen.capturedDidChangeNotification, object: nil)
        NotificationCenter.default.addObserver(self, selector: #selector(avisoCaptura),
                                               name: UIApplication.userDidTakeScreenshotNotification, object: nil)
        revisarGrabacion()

        web.load(URLRequest(url: urlApp))
    }

    /// Vista cuyo contenido iOS no deja capturar (capa interna de un campo de contraseña).
    private static func contenedorSeguro() -> UIView {
        let campo = UITextField()
        campo.isSecureTextEntry = true
        if let lienzo = campo.subviews.first {
            lienzo.subviews.forEach { $0.removeFromSuperview() }
            lienzo.isUserInteractionEnabled = true
            lienzo.removeFromSuperview()
            return lienzo
        }
        return UIView()
    }

    @objc private func revisarGrabacion() {
        tapa.isHidden = !UIScreen.main.isCaptured
    }

    @objc private func avisoCaptura() {
        let alerta = UIAlertController(title: "Contenido protegido",
                                       message: "El material de la Academia es confidencial. No está permitido hacer capturas.",
                                       preferredStyle: .alert)
        alerta.addAction(UIAlertAction(title: "Entendido", style: .default))
        if presentedViewController == nil { present(alerta, animated: true) }
    }

    // Otras webs (herramientas, formularios) se abren en Safari
    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if let url = navigationAction.request.url,
           navigationAction.targetFrame?.isMainFrame == true,
           let host = url.host, host != hostApp,
           url.scheme == "https" || url.scheme == "http" {
            UIApplication.shared.open(url)
            decisionHandler(.cancel)
            return
        }
        decisionHandler(.allow)
    }

    // Enlaces "Abrir ↗" (pestaña nueva): Safari
    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = navigationAction.request.url { UIApplication.shared.open(url) }
        return nil
    }
}
