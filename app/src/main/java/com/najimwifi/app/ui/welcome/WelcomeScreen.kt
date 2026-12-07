package com.najimwifi.app.ui.welcome

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.najimwifi.app.ui.theme.NajimBrandColors
import com.najimwifi.app.ui.theme.StitchTag
import kotlinx.coroutines.launch

private data class WelcomePage(val icon: String, val title: String, val description: String)
private val pages = listOf(
    WelcomePage("◈", "نظّم مبيعاتك", "تتبع حركة بيع كروت الواي فاي بكل سهولة وتعرف على الكروت الأكثر مبيعاً في شبكتك."),
    WelcomePage("▣", "أدِر نقاط البيع", "راقب حسابات المحلات والموزعين بدقة، وتعرف على إيراداتك ومستحقاتك بضغطة زر."),
    WelcomePage("↗", "ضاعف أرباحك", "احصل على تقارير وإحصائيات دقيقة تساعدك على اتخاذ القرارات الصحيحة لنمو شبكتك. ابدأ الآن!")
)

@Composable
fun WelcomeScreen(busy: Boolean, onFinish: () -> Unit) {
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StitchTag(
                "إدارة مبيعات الشبكة",
                color = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
            Text(
                "${pager.currentPage + 1} / ${pages.size}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
        
        // Pager Content
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { index ->
            val page = pages[index]
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Icon Container with Soft Shadow
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surface, // Pure white
                    modifier = Modifier
                        .size(180.dp)
                        .padding(8.dp),
                    shadowElevation = 8.dp // Soft shadow instead of border
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        NajimBrandColors.PrimaryGradientStart.copy(alpha = 0.1f),
                                        NajimBrandColors.PrimaryGradientEnd.copy(alpha = 0.1f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            page.icon,
                            fontSize = 88.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                
                Spacer(Modifier.height(40.dp))
                
                Text(
                    page.title,
                    style = MaterialTheme.typography.headlineLarge, // Tajawal Bold
                    color = MaterialTheme.colorScheme.onSurface, // Dark text
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(Modifier.height(16.dp))
                
                Text(
                    page.description,
                    style = MaterialTheme.typography.bodyLarge, // Cairo Regular
                    color = MaterialTheme.colorScheme.onSurfaceVariant, // Lighter gray
                    textAlign = TextAlign.Center,
                    lineHeight = 28.sp
                )
            }
        }
        
        // Page Indicators
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pages.size) { index ->
                val isSelected = index == pager.currentPage
                val widthState = animateDpAsState(
                    targetValue = if (isSelected) 32.dp else 10.dp,
                    animationSpec = tween(durationMillis = 300),
                    label = "width"
                )
                val colorState = animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    animationSpec = tween(durationMillis = 300),
                    label = "color"
                )
                
                Box(
                    Modifier
                        .width(widthState.value)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(colorState.value)
                )
            }
        }
        
        // Action Buttons
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    if (pager.currentPage == pages.lastIndex) onFinish()
                    else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp), // Minimum touch target
                shape = RoundedCornerShape(12.dp), // Standardized button radius
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(
                    if (pager.currentPage == pages.lastIndex) "ابدأ الآن" else "التالي",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            
            if (pager.currentPage < pages.lastIndex) {
                OutlinedButton(
                    onClick = onFinish,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "تخطي المقدمة",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}