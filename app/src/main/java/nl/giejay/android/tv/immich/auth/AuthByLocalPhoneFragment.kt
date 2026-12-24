package nl.giejay.android.tv.immich.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.github.alexzhirkevich.customqrgenerator.QrData
import com.github.alexzhirkevich.customqrgenerator.vector.QrCodeDrawable
import nl.giejay.android.tv.immich.R
import nl.giejay.android.tv.immich.databinding.FragmentAuthByPhoneBinding
import nl.giejay.android.tv.immich.shared.prefs.PreferenceManager
import timber.log.Timber
import java.io.IOException

/**
 * Sign in by phone without any third-party server: the TV serves a sign-in page on the local
 * network, the phone signs in to Immich through it (SSO or password), and the TV creates its own
 * API key.
 */
class AuthByLocalPhoneFragment : Fragment() {
    private var server: LocalLoginServer? = null
    private var binding: FragmentAuthByPhoneBinding? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val binding = FragmentAuthByPhoneBinding.inflate(inflater, container, false)
        this.binding = binding
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = binding ?: return
        val signIn = PhoneSignIn(
            // The fragment may be gone when the server thread needs a text
            string = requireContext().applicationContext::getString,
            onSignedIn = { hostName, account -> view.post { onSignedIn(hostName, account) } },
        )
        val server = LocalLoginServer(pageTexts(), PreferenceManager.hostName, signIn)
        this.server = server

        val url = try {
            server.start()
        } catch (e: IOException) {
            Timber.e(e, "Could not start the local sign-in server")
            null
        }
        binding.qrProgressBar.visibility = View.GONE
        if (url == null) {
            binding.qrText.text = getString(R.string.local_sign_in_no_network)
            return
        }
        binding.qr.setImageDrawable(QrCodeDrawable(QrData.Url(url)))
        binding.qr.visibility = View.VISIBLE
        binding.qrText.text = getString(R.string.local_sign_in_open_url, url)
    }

    private fun onSignedIn(hostName: String, account: SignedInAccount) {
        if (!isAdded) return
        AccountManager.add(account.name, account.email, hostName, account.apiKey)
        // Fresh back stack: the profiles/sign-in screens shouldn't come back with "back"
        findNavController().navigate(
            AuthByLocalPhoneFragmentDirections.actionGlobalHomeFragment(),
            NavOptions.Builder().setPopUpTo(R.id.nav_graph, true).build()
        )
    }

    private fun pageTexts() = LocalLoginPageTexts(
        title = getString(R.string.app_name),
        serverUrl = getString(R.string.server_url_hint),
        ssoButton = getString(R.string.local_sign_in_sso),
        orPassword = getString(R.string.local_sign_in_or_password),
        email = getString(R.string.local_sign_in_email),
        password = getString(R.string.local_sign_in_password),
        submit = getString(R.string.submit),
        localNetworkNotice = getString(R.string.local_sign_in_notice),
        ssoRedirectNotice = getString(R.string.local_sign_in_sso_redirect),
        tooManyAttempts = getString(R.string.local_sign_in_too_many_attempts)
    )

    override fun onDestroyView() {
        super.onDestroyView()
        server?.stop()
        server = null
        binding = null
    }
}
