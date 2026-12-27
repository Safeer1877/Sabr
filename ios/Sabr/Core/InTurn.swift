/// Does one thing after the other, in the order they were asked for, however long each of them takes.
@MainActor
final class InTurn {
    private var last: Task<Void, Never>?

    nonisolated init() {}

    func run(_ work: @escaping @MainActor () async -> Void) async {
        let before = last
        let next = Task {
            await before?.value
            await work()
        }
        last = next
        await next.value
    }
}
