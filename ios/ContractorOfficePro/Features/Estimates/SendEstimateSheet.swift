import SwiftData
import SwiftUI
import UIKit

/// Two big buttons: English PDF / PDF Español → share sheet → the estimate is marked Sent.
struct SendEstimateSheet: View {
    @Environment(Workspace.self) private var workspace
    @Environment(\.dismiss) private var dismiss
    let estimate: Estimate
    let lines: [LineItem]
    let job: Job?
    let client: Client?
    @State private var shareItem: ShareItem?
    @State private var saveFailed = false

    var body: some View {
        NavigationStack {
            ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                switch EstimateReadiness.check(lines) {
                case .ready:
                    Text(.sendTitle).headingStyle(.title)
                    Text(.sendSubtitle).foregroundStyle(Theme.muted).fixedSize(horizontal: false, vertical: true)
                    let guesses = EstimateReadiness.unconfirmedAIPrices(lines)
                    if guesses > 0 {
                        Label { Text(.sendAiPrices(count: guesses)).fixedSize(horizontal: false, vertical: true) } icon: {
                            Image(systemName: "sparkles")
                        }
                        .font(.callout.weight(.medium))
                        .foregroundStyle(Theme.violet)
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Theme.violet.opacity(0.1), in: .rect(cornerRadius: 12))
                        .accessibilityIdentifier("send-ai-warning")
                    }
                    // Customer communications go out in the customer's language.
                    let customer = workspace.customerLanguage(for: job)
                    let other: AppLanguage = customer == .es ? .en : .es
                    if let client {
                        Text(.sendRecommended(name: client.name, language: String(localized: customer.title)))
                            .font(.headline)
                    }
                    languageButton(customer, title: .sendInLanguage(language: String(localized: customer.title)))
                    Button { share(in: other) } label: {
                        Text(.sendOtherLanguage(language: String(localized: other.title)))
                            .font(.body.weight(.medium)).frame(maxWidth: .infinity, minHeight: 44)
                    }
                    .buttonStyle(.plain)
                    .foregroundStyle(Theme.accent)
                    .accessibilityIdentifier("send-\(other.rawValue)")
                    Label { Text(.sendPrivacy).fixedSize(horizontal: false, vertical: true) } icon: { Image(systemName: "lock.fill") }
                        .font(.footnote).foregroundStyle(Theme.muted)
                case .empty:
                    blocked(.sendBlockedEmpty)
                case .missing(let prices, let quantities):
                    blocked(prices > 0 ? .sendBlockedPrices(count: prices) : .sendBlockedQuantities(count: quantities))
                }
            }
            .padding(20)
            }
            .background(Theme.canvas)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button { dismiss() } label: { Text(.commonCancel) } }
            }
            .sheet(item: $shareItem) { item in
                ActivityView(items: [CustomerMessage(subject: item.subject, body: item.body), item.url]) { completed in
                    shareItem = nil
                    guard completed else { return }
                    do {
                        try workspace.markSent(estimate, language: item.language)
                        dismiss()
                    } catch { saveFailed = true }
                }
                .ignoresSafeArea()
            }
            .alert(Text(.errorSaveFailed), isPresented: $saveFailed) {}
        }
        .presentationDetents([.fraction(0.62), .large])
    }

    private func languageButton(_ language: AppLanguage, title: LocalizedStringResource) -> some View {
        Button { share(in: language) } label: {
            Label { Text(title) } icon: { Image(systemName: "doc.richtext") }
                .font(.title3.weight(.semibold))
                .frame(maxWidth: .infinity, minHeight: 60)
        }
        .primaryActionStyle()
        .accessibilityIdentifier("send-\(language.rawValue)")
    }

    private func blocked(_ message: LocalizedStringResource) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Label { Text(.sendBlockedTitle) } icon: { Image(systemName: "exclamationmark.triangle.fill") }
                .font(.title2.weight(.semibold)).foregroundStyle(Theme.warning)
            Text(message).font(.title3).fixedSize(horizontal: false, vertical: true)
            Button { dismiss() } label: {
                Text(.sendFixNow).font(.title3.weight(.semibold)).frame(maxWidth: .infinity, minHeight: 56)
            }
            .primaryActionStyle()
        }
    }

    private func share(in language: AppLanguage) {
        let input = EstimatePDF.input(estimate: estimate, lines: lines, organization: workspace.organization,
                                      client: client, job: job, language: language)
        do {
            let url = try EstimatePDF.write(EstimatePDF.render(input, language: language), language: language, number: input.number)
            let (subject, body) = EstimatePDF.message(language: language, business: input.businessName, clientName: client?.name)
            shareItem = ShareItem(url: url, language: language, subject: subject, body: body)
        } catch {
            saveFailed = true
        }
    }
}

struct ShareItem: Identifiable {
    let id = UUID()
    let url: URL
    let language: AppLanguage
    var subject = ""
    var body = ""
}

/// The short note that goes with the PDF (in the customer's language); email apps also get it as the subject.
final class CustomerMessage: NSObject, UIActivityItemSource {
    let subject: String
    let body: String
    init(subject: String, body: String) { self.subject = subject; self.body = body }
    func activityViewControllerPlaceholderItem(_ controller: UIActivityViewController) -> Any { body }
    func activityViewController(_ controller: UIActivityViewController, itemForActivityType type: UIActivity.ActivityType?) -> Any? { body }
    func activityViewController(_ controller: UIActivityViewController, subjectForActivityType type: UIActivity.ActivityType?) -> String { subject }
}

/// UIKit share sheet so we know whether the estimate was actually sent (completion handler).
struct ActivityView: UIViewControllerRepresentable {
    let items: [Any]
    let onComplete: (Bool) -> Void

    func makeUIViewController(context: Context) -> UIActivityViewController {
        let controller = UIActivityViewController(activityItems: items, applicationActivities: nil)
        controller.completionWithItemsHandler = { _, completed, _, _ in onComplete(completed) }
        return controller
    }

    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}
