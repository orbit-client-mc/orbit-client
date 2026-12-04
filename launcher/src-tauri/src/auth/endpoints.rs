/// Every URL of the Microsoft to Minecraft login chain; tests point them at a local server.
#[derive(Debug, Clone)]
pub struct Endpoints {
    pub device_code: String,
    pub token: String,
    pub xbox_live: String,
    pub xsts: String,
    pub minecraft_login: String,
    pub profile: String,
}

impl Endpoints {
    pub fn production() -> Self {
        Self {
            device_code: "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
                .into(),
            token: "https://login.microsoftonline.com/consumers/oauth2/v2.0/token".into(),
            xbox_live: "https://user.auth.xboxlive.com/user/authenticate".into(),
            xsts: "https://xsts.auth.xboxlive.com/xsts/authorize".into(),
            minecraft_login: "https://api.minecraftservices.com/authentication/login_with_xbox"
                .into(),
            profile: "https://api.minecraftservices.com/minecraft/profile".into(),
        }
    }

    /// All six endpoints under one base URL, for a local fake server.
    pub fn with_base(base: &str) -> Self {
        let base = base.trim_end_matches('/');
        Self {
            device_code: format!("{base}/devicecode"),
            token: format!("{base}/token"),
            xbox_live: format!("{base}/xbl"),
            xsts: format!("{base}/xsts"),
            minecraft_login: format!("{base}/login"),
            profile: format!("{base}/profile"),
        }
    }
}
