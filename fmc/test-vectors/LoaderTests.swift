import Foundation
import Testing
@testable import WireKit

/// A watch for INFO only: `stub` is the reply to slot 0xFE (nil = stock, never answers).
final class FakeWatch: Requester, @unchecked Sendable {
    var stub: Data?
    var used: [Int: Data] = [:]

    func call(_ c2: UInt16, _ payload: Data, timeout: Duration) async throws -> Data {
        #expect(c2 == Cmd.info, "read only")
        let slot = Int(payload[payload.startIndex])
        if slot == Int(stubSlot) {
            guard let stub else { throw WireError.timeout("no reply to 90A0") }
            return stub
        }
        return Data([0]) + (used[slot] ?? Data())
    }
}

@Test func stockFirmwareIsNil() async throws {
    #expect(try await readLoader(FakeWatch()) == nil)
}

@Test func stubOneHasNoVersion() async throws {
    let w = FakeWatch()
    w.stub = Data([1])
    #expect(try await readLoader(w)?.stub == Stub(version: 1, abiMinor: nil))
}

@Test func readsStubLoaderAndSlots() async throws {
    let w = FakeWatch()
    w.stub = Data([0, 5, 0, 0, 0, 3])
    var loader = Data(header)
    loader[6] = 1
    w.used = [2: Data(header), loaderSlot: loader]
    let s = try #require(try await readLoader(w))
    #expect(s.stub == Stub(version: 5, abiMinor: 3))
    #expect(s.loader?.kind == 1)
    #expect(s.apps == [2: parseHeader(Data(header))!])
    #expect(s.apps[2]?.name == pkg.name)
}

@Test func stubEightReadsSixteenSlots() async throws {
    let w = FakeWatch()
    w.stub = Data([0, 8, 0, 0, 0, 4])
    w.used = [15: Data(header)]
    let s = try #require(try await readLoader(w))
    #expect(s.slots == 16)
    #expect(s.apps == [15: parseHeader(Data(header))!])
    w.stub = Data([0, 7, 0, 0, 0, 4])
    #expect(try await readLoader(w)?.apps == [:], "stub 7: slot 15 isn't read")
}

@Test func garbledStubReplyThrows() async throws {
    let w = FakeWatch()
    w.stub = Data([0, 5])
    await #expect(throws: WireError.refused(0)) { try await readLoader(w) }
}

@Test func watch3ProStubAddsItsModel() {
    #expect(parseStubReply(Data([0, 10, 0, 0, 0, 3, 2])) == Stub(version: 10, abiMinor: 3, model: modelWp3))
    #expect(parseStubReply(Data([0, 10, 0, 0, 0, 3])) == Stub(version: 10, abiMinor: 3, model: modelWp2))
    #expect(parseStubReply(Data([0, 10, 0, 0, 0, 3, 9])) == nil)
}

@Test func aMountedVolumeMeansTheFirmwaresOwnLoader() async throws {
    let w = FakeWatch()
    w.stub = Data([0, 52, 0, 0, 0, 4])
    for (state, own) in [(0, false), (1, false), (2, true), (4, false)] as [(UInt8, Bool)] {
        w.used[Int(volumeSlot)] = Data([state])
        #expect(try await readLoader(w)?.ownLoader == own)
    }
}

@Test func loaderUpdateByVersionThenBuild() {
    func h(_ version: UInt32, _ crc: UInt32) -> PackageHeader { PackageHeader(kind: 1, name: "loader", version: version, crc: crc) }
    let store = h(9, 1), ordered = h(9, 2)
    func update(_ on: PackageHeader?, own: Bool) -> Bool {
        LoaderState(stub: Stub(version: 52, abiMinor: 4), loader: on, apps: [:], ownLoader: own).loaderUpdate(store: store, ordered: ordered)
    }
    for own in [false, true] {
        #expect(update(nil, own: own))
        #expect(update(h(8, 3), own: own))
        #expect(!update(h(10, 3), own: own), "an older one is no update")
        #expect(!update(store, own: own) && !update(ordered, own: own))
    }
    #expect(update(h(9, 3), own: false), "another build of the same version")
    #expect(!update(h(9, 3), own: true), "the firmware's own build")
}

@Test func orderLostToTheFirmwaresLoader() {
    func h(_ crc: UInt32) -> PackageHeader { PackageHeader(kind: 1, name: "loader", version: 9, crc: crc) }
    func lost(_ on: UInt32, ordered: UInt32) -> Bool {
        LoaderState(stub: Stub(version: 52, abiMinor: 4), loader: h(on), apps: [:]).orderLost(store: h(1), ordered: h(ordered))
    }
    #expect(lost(1, ordered: 2))
    #expect(!lost(2, ordered: 2), "it has the order")
    #expect(!lost(1, ordered: 1), "no order on the phone")
    #expect(!lost(3, ordered: 2), "another build stays")
}
