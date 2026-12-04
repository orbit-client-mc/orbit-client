// Chunk vertex format used while a shader pack is active (see PackChunkVertex). It is the vanilla-like format of
// Celeritas plus the values a pack's terrain program reads as gl_Normal, at_tangent, mc_midTexCoord and mc_Entity.

vec3 _vert_decode_position(vec3 pos_id) {
    return pos_id;
}

vec2 _vert_decode_tex_coord(vec2 tex_coord, uint light_coord) {
    return tex_coord;
}

ivec2 _vert_decode_light_coord(uint light_coord) {
    return ivec2((uvec2((light_coord >> 16) & 0xFFFFu) >> uvec2(0, 8)) & uvec2(0xFFu));
}

// Face normal, tangent (w is the handedness), centre of the quad's texture coordinates and the pack's block id.
vec3 _vert_pack_normal;
vec4 _vert_pack_tangent;
vec2 _vert_pack_mid_tex_coord;
float _vert_pack_block_id;

void _vert_init() {
    _vert_fetch();

    _vert_position = _vert_decode_position(a_PosId);
    _vert_tex_diffuse_coord = _vert_decode_tex_coord(a_TexCoord, a_LightCoord);
    _vert_color = a_Color;
    _vert_rdh_factor = _get_rdh_factor();

    uint packed_draw_params = (a_LightCoord & 0xFFFFu);
    // Vertex Material
    _material_params = (packed_draw_params) & 0xFFu;

    // Vertex Mesh ID
    _draw_id  = (packed_draw_params >> 8) & 0xFFu;

    // Vertex Light
    _vert_tex_light_coord = _vert_decode_light_coord(a_LightCoord);

    _vert_pack_normal = a_Normal.xyz;
    _vert_pack_tangent = a_Tangent;
    _vert_pack_mid_tex_coord = a_MidTexCoord;
    _vert_pack_block_id = float(a_BlockId.x);
}

#ifdef VERT_CAN_FETCH_CORNERS
vec3 _vert_corner_position(int corner) {
    return _vert_decode_position(_vert_fetch_corner(corner).a_PosId);
}

vec2 _vert_corner_tex_coord(int corner) {
    _VertInputs v = _vert_fetch_corner(corner);
    return _vert_decode_tex_coord(v.a_TexCoord, v.a_LightCoord);
}

vec4 _vert_corner_color(int corner) {
    return _vert_fetch_corner(corner).a_Color;
}

ivec2 _vert_corner_light_coord(int corner) {
    return _vert_decode_light_coord(_vert_fetch_corner(corner).a_LightCoord);
}
#endif
