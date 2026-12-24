import FocusCore
import FocusDesign
import Observation
import SwiftUI
import WebKit

/// A browser for YouTube, Instagram, Facebook and Reddit with Shorts and Reels
/// removed. It injects the same scripts as the Safari extension, so it works
/// even when the extension is not turned on. Video autoplay is off.
struct FocusBrowserView: View {
    let initialSite: DistractingApp
    var initialURL: URL?

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var browser: BrowserController?

    var body: some View {
        NavigationStack {
            Group {
                if let browser {
                    WebViewContainer(webView: browser.webView)
                        .ignoresSafeArea(edges: .bottom)
                        .overlay(alignment: .top) {
                            if browser.isLoading {
                                ProgressView(value: browser.progress)
                                    .progressViewStyle(.linear)
                                    .tint(Palette.primary)
                            }
                        }
                } else {
                    ProgressView()
                }
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Done") { dismiss() }
                }
                ToolbarItem(placement: .principal) {
                    Menu {
                        ForEach(DistractingApp.browsable) { site in
                            Button(site.displayName, systemImage: site.symbolName) { browser?.load(site.webURL) }
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Text(browser?.host ?? initialSite.displayName).font(.headline)
                            Image(systemName: "chevron.down").font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(.primary)
                    }
                    .accessibilityLabel("Site")
                    .accessibilityValue(browser?.url?.absoluteString ?? "")
                    .accessibilityIdentifier("browser.site")
                }
                ToolbarItemGroup(placement: .bottomBar) {
                    Button("Back", systemImage: "chevron.backward") { browser?.webView.goBack() }
                        .disabled(!(browser?.canGoBack ?? false))
                    Button("Forward", systemImage: "chevron.forward") { browser?.webView.goForward() }
                        .disabled(!(browser?.canGoForward ?? false))
                    Spacer()
                    if let url = browser?.webView.url {
                        ShareLink(item: url)
                    }
                    Button("Reload", systemImage: "arrow.clockwise") { browser?.webView.reload() }
                }
            }
        }
        .task {
            guard browser == nil else { return }
            // The browser always cleans pages, regardless of "Only while Focus Mode is on".
            var settings = model.settings
            settings.web.onlyDuringFocus = false
            let controller = BrowserController(config: .make(settings: settings, focusActive: model.isFocusActive)) { site in
                model.recordWebBlock(site: site)
            }
            controller.load(initialURL ?? initialSite.webURL)
            browser = controller
        }
    }
}

private struct WebViewContainer: UIViewRepresentable {
    let webView: WKWebView

    func makeUIView(context: Context) -> WKWebView { webView }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}

/// Owns the web view, injects the blocker scripts into an isolated content world
/// (pages cannot see or tamper with them) and counts what they block.
@MainActor
@Observable
final class BrowserController: NSObject, WKNavigationDelegate, WKUIDelegate {
    @ObservationIgnored let webView: WKWebView
    private(set) var canGoBack = false
    private(set) var canGoForward = false
    private(set) var isLoading = false
    private(set) var progress = 0.0
    private(set) var host: String?
    private(set) var url: URL?

    @ObservationIgnored private var observations: [NSKeyValueObservation] = []
    @ObservationIgnored private let onBlocked: (String) -> Void

    static let world = WKContentWorld.world(name: "FocusBlocker")

    init(config: WebBlockingConfig, onBlocked: @escaping (String) -> Void) {
        self.onBlocked = onBlocked
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.allowsInlineMediaPlayback = true
        // No autoplay: the next video never starts on its own.
        configuration.mediaTypesRequiringUserActionForPlayback = .all
        // Present as Safari so sites serve their normal mobile layout.
        configuration.applicationNameForUserAgent = "Version/26.0 Mobile/15E148 Safari/604.1"

        let content = WKUserContentController()
        for script in Self.userScripts(config: config) {
            content.addUserScript(script)
        }
        configuration.userContentController = content
        webView = WKWebView(frame: .zero, configuration: configuration)
        super.init()

        content.add(MessageProxy(self), contentWorld: Self.world, name: "focus")
        webView.navigationDelegate = self
        webView.uiDelegate = self
        webView.allowsBackForwardNavigationGestures = true
        observe()
    }

    func load(_ url: URL) {
        webView.load(URLRequest(url: url))
    }

    fileprivate func received(_ body: Any) {
        guard let message = body as? [String: Any], message["type"] as? String == "blocked",
              let site = message["site"] as? String else { return }
        onBlocked(site)
    }

    private func observe() {
        observations = [
            webView.observe(\.canGoBack, options: [.initial, .new]) { [weak self] view, _ in
                MainActor.assumeIsolated { self?.canGoBack = view.canGoBack }
            },
            webView.observe(\.canGoForward, options: [.initial, .new]) { [weak self] view, _ in
                MainActor.assumeIsolated { self?.canGoForward = view.canGoForward }
            },
            webView.observe(\.isLoading, options: [.initial, .new]) { [weak self] view, _ in
                MainActor.assumeIsolated { self?.isLoading = view.isLoading }
            },
            webView.observe(\.estimatedProgress, options: [.new]) { [weak self] view, _ in
                MainActor.assumeIsolated { self?.progress = view.estimatedProgress }
            },
            webView.observe(\.url, options: [.new]) { [weak self] view, _ in
                MainActor.assumeIsolated {
                    self?.url = view.url
                    self?.host = view.url?.host()?.replacingOccurrences(of: "www.", with: "")
                }
            },
        ]
    }

    // MARK: Scripts

    private static func userScripts(config: WebBlockingConfig) -> [WKUserScript] {
        func script(_ source: String) -> WKUserScript {
            WKUserScript(source: source, injectionTime: .atDocumentStart, forMainFrameOnly: true, in: world)
        }
        func resource(_ name: String, _ ext: String) -> String {
            guard let url = Bundle.main.url(forResource: name, withExtension: ext, subdirectory: "content"),
                  let text = try? String(contentsOf: url, encoding: .utf8) else { return "" }
            return text
        }
        let css = resource("youtube", "css") + "\n" + resource("social", "css")
        let cssLiteral = (try? String(data: JSONEncoder().encode(css), encoding: .utf8)) ?? "\"\""
        // Constructed style sheets are not subject to the page's Content-Security-Policy.
        let styleLoader = """
        (function (css) {
          try {
            var sheet = new CSSStyleSheet();
            sheet.replaceSync(css);
            document.adoptedStyleSheets = document.adoptedStyleSheets.concat([sheet]);
          } catch (error) {
            var style = document.createElement('style');
            style.textContent = css;
            (document.head || document.documentElement).appendChild(style);
          }
        })(\(cssLiteral));
        """
        return [
            script("window.__FOCUS_CONFIG__ = \(config.jsonString());"),
            script(resource("rules", "js")),
            script(resource("focus-core", "js")),
            script(resource("sites", "js")),
            script(styleLoader),
        ]
    }

    // MARK: Navigation

    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction) async -> WKNavigationActionPolicy {
        guard let scheme = navigationAction.request.url?.scheme?.lowercased() else { return .cancel }
        // Pages try to bounce people into the native apps (youtube://, instagram://).
        return ["http", "https", "about", "blob", "data"].contains(scheme) ? .allow : .cancel
    }

    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        // Open target=_blank links in the same view.
        if navigationAction.targetFrame == nil { webView.load(navigationAction.request) }
        return nil
    }
}

/// WKUserContentController keeps its handlers alive; this proxy avoids a retain cycle.
private final class MessageProxy: NSObject, WKScriptMessageHandler {
    weak var target: BrowserController?

    init(_ target: BrowserController) {
        self.target = target
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        let body = message.body
        MainActor.assumeIsolated { target?.received(body) }
    }
}
