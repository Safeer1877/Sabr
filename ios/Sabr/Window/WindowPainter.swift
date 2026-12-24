import MetalKit

/// Paints a `Pose` with Metal. The drawing is that of the Android app, step for step: the air on a small
/// picture, that picture over the window, then the stars and whatever floats in front of them.
final class WindowPainter {
    struct Frame {
        /// Pixels for one point.
        let density: Float
        /// The air is soft, so it can be painted small and laid over the window.
        let skyScale: Float
    }

    static let colorFormat = MTLPixelFormat.bgra8Unorm
    static let depthFormat = MTLPixelFormat.depth32Float
    static let samples = 4
    /// Ten bits for each colour, so that the slow turns of the sky show no steps.
    private static let skyFormat = MTLPixelFormat.rgb10a2Unorm
    /// The eye is this many points in front of the glass.
    private static let eye: Float = 1_500
    private static let near: Float = 200
    private static let far: Float = 4_000
    private static let lampBehind: Float = 190
    /// Of a shape, in its own units. Short enough for the rings on the glass to bend it.
    private static let longestEdge: Float = 70

    /// Eight drops side by side, laid out as Metal reads an array of eight.
    private struct Drops {
        var one: SIMD4<Float>, two: SIMD4<Float>, three: SIMD4<Float>, four: SIMD4<Float>
        var five: SIMD4<Float>, six: SIMD4<Float>, seven: SIMD4<Float>, eight: SIMD4<Float>

        init(_ water: [SIMD4<Float>]) {
            (one, two, three, four) = (water[0], water[1], water[2], water[3])
            (five, six, seven, eight) = (water[4], water[5], water[6], water[7])
        }
    }

    private struct Buffers {
        let corners: MTLBuffer, triangles: MTLBuffer, count: Int
    }

    private let device: MTLDevice
    private let queue: MTLCommandQueue
    private let sky: MTLRenderPipelineState
    private let paste: MTLRenderPipelineState
    private let star: MTLRenderPipelineState
    private let solid: MTLRenderPipelineState
    private let flat: MTLDepthStencilState
    private let deep: MTLDepthStencilState
    private let starField: MTLBuffer
    private let shapes: [String: Shape]
    private var buffers: [String: Buffers] = [:]
    private var picture: MTLTexture?

    init?(device: MTLDevice, shapes: [String: Shape]) {
        let field = StarField.make()
        guard
            let queue = device.makeCommandQueue(),
            let library = device.makeDefaultLibrary(),
            let sky = Self.pipeline(device, library, "fullCorner", "skyColour", onScreen: false),
            let paste = Self.pipeline(device, library, "fullCorner", "pasteColour"),
            let star = Self.pipeline(device, library, "starCorner", "starColour", blends: true),
            let solid = Self.pipeline(device, library, "solidCorner", "solidColour", blends: true),
            let flat = Self.depth(device, isOn: false),
            let deep = Self.depth(device, isOn: true),
            let starField = device.makeBuffer(bytes: field, length: field.count * MemoryLayout<SIMD4<Float>>.stride)
        else { return nil }
        self.device = device
        self.queue = queue
        self.sky = sky
        self.paste = paste
        self.star = star
        self.solid = solid
        self.flat = flat
        self.deep = deep
        self.starField = starField
        self.shapes = shapes
    }

    private static func pipeline(
        _ device: MTLDevice, _ library: MTLLibrary, _ corner: String, _ colour: String,
        onScreen: Bool = true, blends: Bool = false
    ) -> MTLRenderPipelineState? {
        let wish = MTLRenderPipelineDescriptor()
        wish.vertexFunction = library.makeFunction(name: corner)
        wish.fragmentFunction = library.makeFunction(name: colour)
        guard let target = wish.colorAttachments[0] else { return nil }
        target.pixelFormat = onScreen ? colorFormat : skyFormat
        if onScreen {
            wish.depthAttachmentPixelFormat = depthFormat
            wish.rasterSampleCount = samples
        }
        if blends {
            // The colours already carry their own transparency.
            target.isBlendingEnabled = true
            target.sourceRGBBlendFactor = .one
            target.sourceAlphaBlendFactor = .one
            target.destinationRGBBlendFactor = .oneMinusSourceAlpha
            target.destinationAlphaBlendFactor = .oneMinusSourceAlpha
        }
        return try? device.makeRenderPipelineState(descriptor: wish)
    }

    private static func depth(_ device: MTLDevice, isOn: Bool) -> MTLDepthStencilState? {
        let wish = MTLDepthStencilDescriptor()
        wish.depthCompareFunction = isOn ? .less : .always
        wish.isDepthWriteEnabled = isOn
        return device.makeDepthStencilState(descriptor: wish)
    }

    /// False if there was nothing to paint on this time.
    func paint(_ pose: Pose, _ frame: Frame, in view: MTKView) -> Bool {
        let pixels = view.drawableSize
        guard
            pixels.width >= 1, pixels.height >= 1,
            let commands = queue.makeCommandBuffer(),
            let air = paintSky(pose, frame, pixels, commands),
            let pass = view.currentRenderPassDescriptor,
            let drawable = view.currentDrawable,
            let brush = commands.makeRenderCommandEncoder(descriptor: pass)
        else { return false }
        brush.setDepthStencilState(flat)
        brush.setRenderPipelineState(paste)
        var target = SIMD4<Float>(Float(pixels.width), Float(pixels.height), 0, 0)
        brush.setFragmentBytes(&target, length: MemoryLayout.size(ofValue: target), index: 0)
        brush.setFragmentTexture(air, index: 0)
        brush.drawPrimitives(type: .triangle, vertexStart: 0, vertexCount: 3)
        if pose.stars > 0, pose.starStrength > 0 { paintStars(pose, frame, brush) }
        if !pose.solids.isEmpty { paintSolids(pose, brush) }
        brush.endEncoding()
        commands.present(drawable)
        commands.commit()
        return true
    }

    // MARK: - The air

    private struct SkyInput {
        var size: SIMD4<Float>, moment: SIMD4<Float>, lamp: SIMD4<Float>, floorPool: SIMD4<Float>, dawn: SIMD4<Float>
        var skyTop: SIMD4<Float>, skyMiddle: SIMD4<Float>, skyBottom: SIMD4<Float>
        var cloudOne: SIMD4<Float>, cloudTwo: SIMD4<Float>, light: SIMD4<Float>
        var rimOne: SIMD4<Float>, rimTwo: SIMD4<Float>, ground: SIMD4<Float>
        var drops: Drops
    }

    private func paintSky(_ pose: Pose, _ frame: Frame, _ pixels: CGSize, _ commands: MTLCommandBuffer) -> MTLTexture? {
        let width = max(1, Int((Float(pixels.width) * frame.skyScale).rounded(.up)))
        let height = max(1, Int((Float(pixels.height) * frame.skyScale).rounded(.up)))
        if picture?.width != width || picture?.height != height {
            let wish = MTLTextureDescriptor.texture2DDescriptor(
                pixelFormat: Self.skyFormat, width: width, height: height, mipmapped: false
            )
            wish.usage = [.renderTarget, .shaderRead]
            wish.storageMode = .private
            picture = device.makeTexture(descriptor: wish)
        }
        let pass = MTLRenderPassDescriptor()
        pass.colorAttachments[0].texture = picture
        pass.colorAttachments[0].loadAction = .dontCare
        pass.colorAttachments[0].storeAction = .store
        guard let picture, let brush = commands.makeRenderCommandEncoder(descriptor: pass) else { return nil }
        let palette = pose.palette
        var input = SkyInput(
            size: SIMD4(pose.width, pose.height, frame.density * frame.skyScale, pose.corner),
            moment: SIMD4(pose.time, pose.power, pose.glow, palette.dark),
            lamp: SIMD4(pose.lamp.x, pose.lamp.y, pose.tilt.x, pose.tilt.y),
            floorPool: pose.floorPool,
            dawn: SIMD4(pose.dawn, pose.lift),
            skyTop: SIMD4(palette.skyTop, 1), skyMiddle: SIMD4(palette.skyMiddle, 1), skyBottom: SIMD4(palette.skyBottom, 1),
            cloudOne: SIMD4(palette.cloudOne, 1), cloudTwo: SIMD4(palette.cloudTwo, 1), light: SIMD4(palette.light, 1),
            rimOne: SIMD4(palette.rimOne, 1), rimTwo: SIMD4(palette.rimTwo, 1), ground: SIMD4(palette.ground, 1),
            drops: Drops(pose.water)
        )
        brush.setRenderPipelineState(sky)
        brush.setFragmentBytes(&input, length: MemoryLayout<SkyInput>.size, index: 0)
        brush.drawPrimitives(type: .triangle, vertexStart: 0, vertexCount: 3)
        brush.endEncoding()
        return picture
    }

    // MARK: - The stars

    private struct StarInput {
        var size: SIMD4<Float>, moment: SIMD4<Float>, colour: SIMD4<Float>
        var drops: Drops
    }

    private func paintStars(_ pose: Pose, _ frame: Frame, _ brush: MTLRenderCommandEncoder) {
        var input = StarInput(
            size: SIMD4(pose.width, pose.height, frame.density, pose.time),
            moment: SIMD4(pose.tilt.x, pose.tilt.y, pose.stars, pose.starSlide),
            colour: SIMD4(pose.palette.star, pose.starStrength),
            drops: Drops(pose.water)
        )
        brush.setRenderPipelineState(star)
        brush.setVertexBuffer(starField, offset: 0, index: 0)
        brush.setVertexBytes(&input, length: MemoryLayout<StarInput>.size, index: 1)
        brush.setFragmentBytes(&input, length: MemoryLayout<StarInput>.size, index: 1)
        let count = min(StarField.count, Int(pose.stars.rounded(.up)))
        brush.drawPrimitives(type: .point, vertexStart: 0, vertexCount: count)
    }

    // MARK: - What floats

    private struct RoomInput {
        var lens: Matrix
        var light: SIMD4<Float>, rimOne: SIMD4<Float>, rimTwo: SIMD4<Float>, skyTop: SIMD4<Float>
        var lamp: SIMD4<Float>, moment: SIMD4<Float>
        var drops: Drops
    }

    private struct SolidInput {
        var model: Matrix
        var colour: SIMD4<Float>, deep: SIMD4<Float>, shape: SIMD4<Float>
    }

    private func paintSolids(_ pose: Pose, _ brush: MTLRenderCommandEncoder) {
        let palette = pose.palette
        var room = RoomInput(
            lens: lens(pose),
            light: SIMD4(palette.light, 1), rimOne: SIMD4(palette.rimOne, 1),
            rimTwo: SIMD4(palette.rimTwo, 1), skyTop: SIMD4(palette.skyTop, 1),
            lamp: SIMD4(0, pose.height / 2 - pose.lamp.y, -Self.eye - Self.lampBehind, pose.power),
            moment: SIMD4(palette.dark, pose.width, pose.height, 0),
            drops: Drops(pose.water)
        )
        brush.setRenderPipelineState(solid)
        brush.setDepthStencilState(deep)
        brush.setVertexBytes(&room, length: MemoryLayout<RoomInput>.size, index: 1)
        brush.setFragmentBytes(&room, length: MemoryLayout<RoomInput>.size, index: 1)
        // From places on the screen, in points from its top left corner, to the room in front of the eye.
        let toRoom = Matrix.move(-pose.width / 2, pose.height / 2, -Self.eye) * Matrix.scale(1, -1, 1)
        for placed in pose.solids {
            guard let shape = upload(placed.shape) else { continue }
            let model = toRoom * placed.model
            let along = model.x
            let scale = (along.x * along.x + along.y * along.y + along.z * along.z).squareRoot()
            let colour = towards(palette.solid, towards(palette.light, Colour(1, 1, 1), 0.3), placed.warmth)
            let shade = towards(palette.solidDeep, towards(palette.light, palette.rimTwo, 0.45), placed.warmth)
            var input = SolidInput(
                model: model,
                colour: SIMD4(colour, placed.alpha),
                deep: SIMD4(shade, placed.lit),
                shape: SIMD4(placed.height, Float(placed.material.rawValue), 1 / max(scale, 1e-6), 0)
            )
            brush.setVertexBuffer(shape.corners, offset: 0, index: 0)
            brush.setVertexBytes(&input, length: MemoryLayout<SolidInput>.size, index: 2)
            brush.setFragmentBytes(&input, length: MemoryLayout<SolidInput>.size, index: 2)
            brush.drawIndexedPrimitives(
                type: .triangle, indexCount: shape.count, indexType: .uint16,
                indexBuffer: shape.triangles, indexBufferOffset: 0
            )
        }
    }

    private func upload(_ name: String) -> Buffers? {
        if let ready = buffers[name] { return ready }
        guard
            let mesh = name == Arrangement.bead ? Shapes.bead() : shapes[name]?.solid().fine(longest: Self.longestEdge),
            let corners = device.makeBuffer(bytes: mesh.corners, length: mesh.corners.count * MemoryLayout<Float>.stride),
            let triangles = device.makeBuffer(
                bytes: mesh.triangles, length: mesh.triangles.count * MemoryLayout<UInt16>.stride
            )
        else { return nil }
        let made = Buffers(corners: corners, triangles: triangles, count: mesh.triangles.count)
        buffers[name] = made
        return made
    }

    /// Metal measures depth from 0 to 1, where Android measures it from -1 to 1.
    private func lens(_ pose: Pose) -> Matrix {
        let deep = Self.far - Self.near
        return Matrix(
            x: SIMD4(2 * Self.eye / pose.width, 0, 0, 0),
            y: SIMD4(0, 2 * Self.eye / pose.height, 0, 0),
            z: SIMD4(0, 0, -Self.far / deep, -1),
            w: SIMD4(0, 0, -Self.far * Self.near / deep, 0)
        )
    }

    private func towards(_ from: Colour, _ to: Colour, _ amount: Float) -> Colour { from + (to - from) * amount }
}

/// Always the same sky, so that a star keeps its place. The first stars leave room for the number.
enum StarField {
    static let count = 1_000
    private static let early = 60
    private static let tries = 30

    static func make() -> [SIMD4<Float>] {
        var dice = Dice(state: 7)
        return (0..<count).map { day in
            var x: Float = 0, y: Float = 0
            let room: Float = day < early ? 0.39 : 0.27
            for _ in 0..<tries {
                x = 0.05 + dice.next() * 0.9
                y = 0.085 + dice.next() * 0.43
                let across = x - 0.5, down = (y - 0.36) * 1.9
                if (across * across + down * down).squareRoot() >= room { break }
            }
            let near = dice.next()
            return SIMD4(x, y, near * (near * near.squareRoot()).squareRoot(), Float(day))
        }
    }

    /// Swift's own dice fall differently every time; these never do.
    private struct Dice {
        var state: UInt64

        mutating func next() -> Float {
            state &+= 0x9E37_79B9_7F4A_7C15
            var z = state
            z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
            z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
            return Float((z ^ (z >> 31)) >> 40) / Float(1 << 24)
        }
    }
}
